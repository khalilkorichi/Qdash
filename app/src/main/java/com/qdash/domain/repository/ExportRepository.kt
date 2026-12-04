package com.qdash.domain.repository

import com.qdash.domain.model.ExportReportRequest
import com.qdash.domain.model.ExportResult

interface ExportRepository {
    suspend fun exportPdfReport(request: ExportReportRequest): ExportResult
    suspend fun exportCsvReport(request: ExportReportRequest): ExportResult =
        ExportResult(success = false, fileName = "", fileUri = null, message = "تصدير CSV غير مدعوم.")
}
