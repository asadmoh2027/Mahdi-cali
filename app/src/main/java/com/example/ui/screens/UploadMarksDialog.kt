package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Exam
import com.example.data.MarksCsvParser
import com.example.data.SchoolClass
import com.example.data.Student
import com.example.ui.theme.DarkText
import com.example.ui.theme.FailRed
import com.example.ui.theme.MutedText
import com.example.ui.theme.PassGreen
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealPrimary

@Composable
fun UploadMarksDialog(
    exams: List<Exam>,
    classes: List<SchoolClass>,
    students: List<Student>,
    initialExam: Exam? = null,
    lockExamSelection: Boolean = false,
    onDismiss: () -> Unit,
    onDownloadTemplate: (Long) -> Unit,
    onUploadMarks: (Long, String, (Int, Int, String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var selectedExamId by remember(initialExam, exams) {
        mutableLongStateOf(initialExam?.id ?: exams.firstOrNull()?.id ?: 0L)
    }
    var csvText by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var isUploading by remember { mutableStateOf(false) }

    val selectedExam = remember(selectedExamId, exams, initialExam) {
        if (lockExamSelection && initialExam != null) {
            initialExam
        } else {
            exams.find { it.id == selectedExamId } ?: initialExam
        }
    }

    val classStudents = remember(selectedExam, students) {
        if (selectedExam == null) emptyList()
        else students.filter { it.classId == selectedExam.classId && it.status != "DELETED" }
    }

    val className = remember(selectedExam, classes) {
        classes.find { it.id == selectedExam?.classId }?.name ?: "Fasal"
    }

    val parseResult = remember(csvText, selectedExam, classStudents) {
        if (selectedExam == null || csvText.isBlank()) {
            null
        } else {
            MarksCsvParser.parse(csvText, selectedExam, classStudents)
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                if (!content.isNullOrBlank()) {
                    csvText = content
                    fileName = uri.lastPathSegment?.substringAfterLast('/')
                    statusIsError = false
                    statusMessage = "Faylka si guul leh ayaa loo akhriyay! Hubi hordhaca hoose ka hor intaadan kaydin."
                } else {
                    statusIsError = true
                    statusMessage = "Faylka aad dooratay wuu madhan yahay."
                }
            } catch (e: Exception) {
                statusIsError = true
                statusMessage = "Khalad akhrinta faylka: ${e.localizedMessage}"
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FileUpload,
                    contentDescription = null,
                    tint = TealPrimary
                )
                Text(
                    text = "Soo Geli Dhibcaha (CSV)",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = TealDark
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedExam == null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Fadlan marka hore abuur maado/imtixaan si aad dhibco u soo geliso.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    // Exam selector if not locked
                    if (!lockExamSelection && exams.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "1. Dooro Imtixaanka / Maadada",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = TealPrimary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                exams.forEach { exam ->
                                    val cName = classes.find { it.id == exam.classId }?.name ?: ""
                                    val label = if (cName.isNotBlank()) "${exam.subject} • $cName (${exam.name})" else "${exam.subject} (${exam.name})"
                                    FilterChip(
                                        selected = selectedExamId == exam.id,
                                        onClick = {
                                            selectedExamId = exam.id
                                            statusMessage = null
                                        },
                                        label = {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag("upload_exam_chip_${exam.id}")
                                    )
                                }
                            }
                        }
                    }

                    // Active exam info card
                    Surface(
                        color = TealContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${selectedExam.subject} — ${selectedExam.name}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = TealDark
                            )
                            val maxStr = if (selectedExam.totalMarks % 1.0 == 0.0) selectedExam.totalMarks.toInt().toString() else selectedExam.totalMarks.toString()
                            Text(
                                text = "Fasalka: $className • Ardayda: ${classStudents.size} • Ugu badan: $maxStr",
                                fontSize = 11.sp,
                                color = DarkText
                            )
                        }
                    }

                    // Quick format hint
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = TealPrimary,
                                modifier = Modifier.size(16.dp).padding(top = 1.dp)
                            )
                            Text(
                                text = "Soo deji Template CSV ama ku dheji sadarada qaabka: StudentID, Magaca, Dhibcaha, Status (ABSENT/MAQAN haddii uu maqan yahay). Waxa kale oo ay aqbashaa StudentID, Dhibcaha ama Magaca, Dhibcaha.",
                                fontSize = 11.sp,
                                color = DarkText,
                                lineHeight = 15.sp
                            )
                        }
                    }

                    // Pick CSV & Download Template buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                filePicker.launch(
                                    arrayOf(
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/csv",
                                        "text/plain",
                                        "*/*"
                                    )
                                )
                            },
                            enabled = !isUploading,
                            colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pick_marks_csv_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Dooro CSV", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { onDownloadTemplate(selectedExam.id) },
                            enabled = !isUploading,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TealPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("download_marks_template_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = TealPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Template",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TealPrimary
                            )
                        }
                    }

                    if (!fileName.isNullOrBlank()) {
                        Text(
                            text = "Faylka la doortay: $fileName",
                            fontSize = 11.sp,
                            color = TealDark,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedTextField(
                        value = csvText,
                        onValueChange = {
                            csvText = it
                            statusMessage = null
                        },
                        enabled = !isUploading,
                        label = { Text("Xogta CSV (ku dheji ama ka dooro fayl)") },
                        placeholder = {
                            Text(
                                "StudentID,StudentName,Score,Status\nAUTO-001,Ali Ahmed,42,PRESENT\nAUTO-002,Fadumo Hassan,0,ABSENT",
                                fontSize = 11.sp
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .testTag("marks_csv_input")
                    )

                    if (isUploading) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = TealPrimary
                        )
                    }

                    // Status message banner
                    AnimatedVisibility(visible = statusMessage != null) {
                        Surface(
                            color = if (statusIsError) MaterialTheme.colorScheme.errorContainer else TealContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = statusMessage.orEmpty(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (statusIsError) MaterialTheme.colorScheme.onErrorContainer else TealDark,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { statusMessage = null }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Xir farriinta",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Live parsed preview
                    parseResult?.let { result ->
                        val absentCount = result.validRows.count { it.isAbsent }
                        val maxStr = if (selectedExam.totalMarks % 1.0 == 0.0) selectedExam.totalMarks.toInt().toString() else selectedExam.totalMarks.toString()

                        HorizontalDivider()

                        Text(
                            text = "Hordhaca Xogta (Preview)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TealDark
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SummaryPill(
                                text = "Sax: ${result.validRows.size}",
                                bgColor = PassGreen.copy(alpha = 0.14f),
                                textColor = PassGreen
                            )
                            if (absentCount > 0) {
                                SummaryPill(
                                    text = "Maqan: $absentCount",
                                    bgColor = Color(0xFFFEF3C7),
                                    textColor = Color(0xFF92400E)
                                )
                            }
                            if (result.errors.isNotEmpty()) {
                                SummaryPill(
                                    text = "Khalad: ${result.errors.size}",
                                    bgColor = FailRed.copy(alpha = 0.14f),
                                    textColor = FailRed
                                )
                            }
                            if (result.duplicateCount > 0) {
                                SummaryPill(
                                    text = "Ku celcelin: ${result.duplicateCount}",
                                    bgColor = MaterialTheme.colorScheme.surfaceVariant,
                                    textColor = DarkText
                                )
                            }
                        }

                        if (result.validRows.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    result.validRows.take(6).forEach { row ->
                                        val scoreLabel = if (row.isAbsent) {
                                            "MAQAN"
                                        } else {
                                            val s = if (row.score % 1.0 == 0.0) row.score.toInt().toString() else row.score.toString()
                                            "$s / $maxStr"
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    tint = if (row.isAbsent) Color(0xFFB45309) else PassGreen,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = "${row.student.name} (${row.student.studentId})",
                                                    fontSize = 11.sp,
                                                    color = DarkText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = scoreLabel,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (row.isAbsent) Color(0xFFB45309) else TealDark
                                            )
                                        }
                                    }
                                    if (result.validRows.size > 6) {
                                        Text(
                                            text = "+ ${result.validRows.size - 6} arday kale oo diyaar u ah in la kaydiyo",
                                            fontSize = 10.sp,
                                            color = MutedText
                                        )
                                    }
                                }
                            }
                        }

                        if (result.errors.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ErrorOutline,
                                            contentDescription = null,
                                            tint = FailRed,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Sadarada khaldan (waa la boodi doonaa):",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = FailRed
                                        )
                                    }
                                    result.errors.take(4).forEach { err ->
                                        Text(
                                            text = "• Sadarka ${err.lineNumber}: ${err.reason}",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (result.errors.size > 4) {
                                        Text(
                                            text = "+ ${result.errors.size - 4} khalad oo kale...",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val validCount = parseResult?.validRows?.size ?: 0
            Button(
                onClick = {
                    val target = selectedExam ?: return@Button
                    isUploading = true
                    statusMessage = null
                    onUploadMarks(target.id, csvText) { savedCount, errorCount, msg ->
                        isUploading = false
                        statusIsError = savedCount == 0 && errorCount >= 0
                        statusMessage = msg
                        if (savedCount > 0) {
                            onDismiss()
                        }
                    }
                },
                enabled = !isUploading && selectedExam != null && validCount > 0,
                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_upload_marks_button")
            ) {
                Text(
                    text = if (validCount > 0) "Kaydi ($validCount)" else "Kaydi Dhibcaha",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isUploading,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Ka Noqo")
            }
        }
    )
}

@Composable
private fun SummaryPill(
    text: String,
    bgColor: Color,
    textColor: Color
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
