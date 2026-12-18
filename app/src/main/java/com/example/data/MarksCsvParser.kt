package com.example.data

import java.util.Locale

data class ParsedMarkRow(
    val lineNumber: Int,
    val student: Student,
    val score: Double,
    val isAbsent: Boolean
)

data class MarkParseError(
    val lineNumber: Int,
    val rawLine: String,
    val reason: String
)

data class MarksCsvParseResult(
    val validRows: List<ParsedMarkRow>,
    val errors: List<MarkParseError>,
    val duplicateCount: Int
)

object MarksCsvParser {

    private val ABSENT_TOKENS = setOf("absent", "maqan", "abs", "a", "m")
    private val PRESENT_TOKENS = setOf("present", "jooga", "p", "j", "ok", "")

    fun parse(
        csvData: String,
        exam: Exam,
        classStudents: List<Student>
    ): MarksCsvParseResult {
        if (csvData.isBlank()) {
            return MarksCsvParseResult(emptyList(), emptyList(), 0)
        }

        val normalized = csvData
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")

        val lines = normalized.split("\n")
        val byStudentId = classStudents.associateBy { it.studentId.trim().lowercase(Locale.ROOT) }
        val byAdmission = classStudents
            .filter { it.admissionNumber.isNotBlank() }
            .associateBy { it.admissionNumber.trim().lowercase(Locale.ROOT) }
        val byName = classStudents.associateBy { normalizeName(it.name) }

        val matchedByDbId = linkedMapOf<Long, ParsedMarkRow>()
        val errors = mutableListOf<MarkParseError>()
        var duplicateCount = 0

        lines.forEachIndexed { idx, raw ->
            val lineNumber = idx + 1
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return@forEachIndexed

            val delimiter = detectDelimiter(trimmed)
            val cols = splitCsvLine(trimmed, delimiter).map { it.trim() }

            if (isHeaderRow(cols, lineNumber)) return@forEachIndexed

            val (student, scoreToken, statusToken) = extractFields(
                cols = cols,
                byStudentId = byStudentId,
                byAdmission = byAdmission,
                byName = byName
            )

            if (student == null) {
                errors.add(
                    MarkParseError(
                        lineNumber = lineNumber,
                        rawLine = trimmed,
                        reason = "Ardayga lama helin fasalkan (ID ama magac khaldan)"
                    )
                )
                return@forEachIndexed
            }

            if (student.classId != exam.classId) {
                errors.add(
                    MarkParseError(
                        lineNumber = lineNumber,
                        rawLine = trimmed,
                        reason = "Ardaygani kama tirsana fasalka imtixaanka"
                    )
                )
                return@forEachIndexed
            }

            val cleanScore = scoreToken.trim().lowercase(Locale.ROOT)
            val cleanStatus = statusToken.trim().lowercase(Locale.ROOT)

            val isAbsent = cleanScore in ABSENT_TOKENS || cleanStatus in ABSENT_TOKENS

            if (isAbsent) {
                if (matchedByDbId.containsKey(student.id)) duplicateCount++
                matchedByDbId[student.id] = ParsedMarkRow(
                    lineNumber = lineNumber,
                    student = student,
                    score = 0.0,
                    isAbsent = true
                )
                return@forEachIndexed
            }

            if (cleanScore.isEmpty()) {
                errors.add(
                    MarkParseError(
                        lineNumber = lineNumber,
                        rawLine = trimmed,
                        reason = "Dhibicdu way madhan tahay"
                    )
                )
                return@forEachIndexed
            }

            val parsedScore = cleanScore.replace(',', '.').toDoubleOrNull()
            if (parsedScore == null) {
                errors.add(
                    MarkParseError(
                        lineNumber = lineNumber,
                        rawLine = trimmed,
                        reason = "Qiime aan sax ahayn: '$scoreToken'"
                    )
                )
                return@forEachIndexed
            }

            if (parsedScore < 0.0 || parsedScore > exam.totalMarks) {
                val maxLabel = if (exam.totalMarks % 1.0 == 0.0) exam.totalMarks.toInt().toString() else exam.totalMarks.toString()
                errors.add(
                    MarkParseError(
                        lineNumber = lineNumber,
                        rawLine = trimmed,
                        reason = "Dhibicda ($parsedScore) waa inay u dhaxaysaa 0 ilaa $maxLabel"
                    )
                )
                return@forEachIndexed
            }

            if (cleanStatus.isNotEmpty() && cleanStatus !in PRESENT_TOKENS) {
                // Unknown non-absent status string is ignored as present rather than failing valid scores
            }

            if (matchedByDbId.containsKey(student.id)) duplicateCount++
            matchedByDbId[student.id] = ParsedMarkRow(
                lineNumber = lineNumber,
                student = student,
                score = parsedScore,
                isAbsent = false
            )
        }

        return MarksCsvParseResult(
            validRows = matchedByDbId.values.toList(),
            errors = errors,
            duplicateCount = duplicateCount
        )
    }

    private fun extractFields(
        cols: List<String>,
        byStudentId: Map<String, Student>,
        byAdmission: Map<String, Student>,
        byName: Map<String, Student>
    ): Triple<Student?, String, String> {
        fun findStudent(token: String?): Student? {
            if (token.isNullOrBlank()) return null
            val key = token.trim().lowercase(Locale.ROOT)
            byStudentId[key]?.let { return it }
            byAdmission[key]?.let { return it }
            return byName[normalizeName(token)]
        }

        return when {
            cols.size >= 4 -> {
                // Standard template: StudentID, StudentName, Score, Status
                val s = findStudent(cols[0]) ?: findStudent(cols[1])
                Triple(s, cols[2], cols[3])
            }
            cols.size == 3 -> {
                val c0 = findStudent(cols[0])
                val c1 = findStudent(cols[1])
                val col1LooksNumericOrAbsent = isScoreOrAbsentToken(cols[1])
                when {
                    c0 != null && col1LooksNumericOrAbsent -> {
                        // StudentID/Name, Score, Status
                        Triple(c0, cols[1], cols[2])
                    }
                    c0 != null || c1 != null -> {
                        // StudentID, Name, Score
                        Triple(c0 ?: c1, cols[2], "")
                    }
                    else -> Triple(null, cols[2], "")
                }
            }
            cols.size == 2 -> {
                // StudentID/Name, Score
                val s = findStudent(cols[0])
                Triple(s, cols[1], "")
            }
            else -> Triple(null, "", "")
        }
    }

    private fun isScoreOrAbsentToken(token: String): Boolean {
        val clean = token.trim().lowercase(Locale.ROOT)
        if (clean in ABSENT_TOKENS) return true
        return clean.replace(',', '.').toDoubleOrNull() != null
    }

    private fun isHeaderRow(cols: List<String>, lineNumber: Int): Boolean {
        if (lineNumber > 2) return false
        val joined = cols.joinToString(" ").lowercase(Locale.ROOT)
        val hasNumericScore = cols.drop(1).any { it.replace(',', '.').toDoubleOrNull() != null }
        if (hasNumericScore) return false
        return listOf("studentid", "student id", "student_id", "magaca", "full name", "dhibcaha", "score", "marks")
            .any { joined.contains(it) }
    }

    private fun normalizeName(value: String): String =
        value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    private fun detectDelimiter(line: String): Char {
        return when {
            line.contains('\t') -> '\t'
            line.count { it == ';' } > line.count { it == ',' } -> ';'
            else -> ','
        }
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    fun buildTemplateCsv(
        students: List<Student>,
        existingMarks: List<ExamMark>
    ): String {
        val marksByStudent = existingMarks.associateBy { it.studentId }
        val sb = StringBuilder()
        sb.appendLine("StudentID,StudentName,Score,Status")
        students.sortedBy { it.name.lowercase(Locale.ROOT) }.forEach { s ->
            val m = marksByStudent[s.id]
            val scoreText = when {
                m == null || m.isAbsent -> ""
                m.score % 1.0 == 0.0 -> m.score.toInt().toString()
                else -> m.score.toString()
            }
            val statusText = if (m?.isAbsent == true) "ABSENT" else "PRESENT"
            val escapedName = escapeCsv(s.name)
            val escapedId = escapeCsv(s.studentId)
            sb.appendLine("$escapedId,$escapedName,$scoreText,$statusText")
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
