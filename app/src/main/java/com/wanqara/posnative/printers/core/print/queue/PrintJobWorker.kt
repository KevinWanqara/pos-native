package com.wanqara.posnative.printers.core.print.queue

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.wanqara.posnative.printers.core.print.utils.printer1.Discrimination
import com.wanqara.posnative.printers.core.print.utils.printer1.PrintDiagnosticsBus
import com.wanqara.posnative.printers.core.print.utils.printer1.PrinterBuilder
import com.wanqara.posnative.printers.core.print.utils.schema.NetworkPrintHandler
import com.wanqara.posnative.printers.core.print.utils.schema.SchemaParser
import com.wanqara.posnative.printers.data.database.DatabaseProvider
import com.wanqara.posnative.printers.data.database.repositories.PrinterRepository
import com.wanqara.posnative.printers.domain.services.GetAllPrinters

class PrintJobWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "PrintJobWorker"
        private const val RESULT_SUCCESS = "result_success"
        private const val RESULT_MESSAGE = "result_message"
    }

    override suspend fun doWork(): Result {
        val uriRaw = PrintJobQueueManager.uriFrom(inputData)
        val workId = id.toString()
        val createdAt = PrintJobQueueManager.createdAtFrom(inputData).takeIf { it > 0L } ?: System.currentTimeMillis()
        val foregroundNotificationId = PrintJobQueueManager.foregroundNotificationIdFrom(workId)
        val terminalNotificationId = PrintJobQueueManager.terminalNotificationIdFrom(workId)
        val notifier = PrintJobNotifier(applicationContext)
        notifier.ensureChannel()

        val descriptor = PrintJobDescriptorResolver.resolve(
            applicationContext,
            Uri.parse(uriRaw ?: "")
        )

        // ── Validation: empty URI ──
        if (uriRaw.isNullOrBlank()) {
            val errorMsg = "No se pudo iniciar: URI no válida o vacía"
            Log.e(TAG, "Job failed before start: workId=$workId reason=no_uri")
            notifier.showFailure(
                notificationId = terminalNotificationId,
                workId = workId,
                createdAt = createdAt,
                jobType = "Desconocido",
                tenant = descriptor.tenant,
                contentText = errorMsg
            )
            return Result.failure(
                workDataOf(RESULT_SUCCESS to false, RESULT_MESSAGE to errorMsg)
            )
        }

        // ── Foreground notification: running ──
        // Wrapped in try-catch: on Android 12+ the system may block foreground service
        // starts when the app is in the background. The print job still runs — just without
        // the persistent foreground notification.
        try {
            setForeground(
                ForegroundInfo(
                    foregroundNotificationId,
                    notifier.showRunning(
                        notificationId = foregroundNotificationId,
                        workId = workId,
                        createdAt = createdAt,
                        jobType = descriptor.jobType,
                        tenant = descriptor.tenant,
                        contentText = "Iniciando trabajo de impresión"
                    ),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            )
        } catch (e: Exception) {
            // ForegroundServiceStartNotAllowedException or InvalidForegroundServiceTypeException
            // The job continues running in the background — notifications still work.
            Log.w(TAG, "Could not promote to foreground (Android background restriction): ${e.message}")
        }

        // ── Diagnostics listeners ──
        val transportListener: (PrinterBuilder.PrinterDiagnosticsEvent) -> Unit = { evt ->
            val ms = evt.endTimestamp - evt.startTimestamp
            val line = "JOB_TRANSPORT ok=${evt.success} type=${evt.transportType} target=${evt.address ?: "-"}:${evt.port ?: "-"} bytes=${evt.bytesLength} dur=${ms}ms${evt.errorMessage?.let { " error=$it" } ?: ""}"
            PrintDiagnosticsBus.appendPersistentLog(applicationContext, line)
        }
        val phaseListener: (PrintDiagnosticsBus.PhaseEvent) -> Unit = { evt ->
            val line = "JOB_PHASE doc=${evt.documentType} phase=${evt.phase} dur=${evt.durationMs}ms ok=${evt.success}${evt.extra?.let { " extra=$it" } ?: ""}"
            PrintDiagnosticsBus.appendPersistentLog(applicationContext, line)
        }

        PrinterBuilder.diagnosticsListener = transportListener
        PrintDiagnosticsBus.phaseListener = phaseListener

        val uri = Uri.parse(uriRaw)
        val startedAt = System.currentTimeMillis()
        var success = false
        var resultMessage = "Error desconocido"

        try {
            PrintDiagnosticsBus.appendPersistentLog(applicationContext, "JOB_START id=$workId uri=$uriRaw")

            if (SchemaParser.isSendToPrintSchema(uri)) {
                // ── Schema-based printing (send-to-print) ──
                Log.d(TAG, "SCHEMA_RECEIVED raw=$uriRaw")
                PrintDiagnosticsBus.appendPersistentLog(applicationContext, "SCHEMA_RECEIVED raw=$uriRaw")
                val configs = SchemaParser.parse(uri)
                if (configs.isEmpty()) {
                    resultMessage = "El esquema de impresión no contiene configuraciones válidas — verifique el formato de la URL"
                } else {
                    notifier.updateRunning(
                        notificationId = foregroundNotificationId,
                        workId = workId,
                        createdAt = createdAt,
                        jobType = descriptor.jobType,
                        tenant = descriptor.tenant,
                        contentText = "Procesando 0/${configs.size} elementos"
                    )
                    val handler = NetworkPrintHandler(applicationContext)
                    var schemaSuccessCount = 0
                    var schemaErrorCount = 0
                    success = handler.handleConfigs(configs) { current, total, config, ok ->
                        if (ok) schemaSuccessCount++ else schemaErrorCount++
                        val status = if (ok) "ok" else "error"
                        notifier.updateRunning(
                            notificationId = foregroundNotificationId,
                            workId = workId,
                            createdAt = createdAt,
                            jobType = descriptor.jobType,
                            tenant = descriptor.tenant,
                            contentText = "Elemento $current/$total — ${config.type} → ${config.target} [$status]"
                        )
                    }
                    resultMessage = if (success) {
                        "Impresión por esquema completada ($schemaSuccessCount/${configs.size} exitosos)"
                    } else {
                        "Impresión parcial: $schemaSuccessCount/${configs.size} completadas, $schemaErrorCount fallaron — verifique conectividad a los servidores de impresión"
                    }
                }
            } else {
                // ── Command-based printing (wanqaraprintermobile://) ──
                val data = uri.schemeSpecificPart
                if (data.isNullOrBlank()) {
                    resultMessage = "La URI no contiene comandos de impresión — verifique que el sistema envía el formato correcto"
                } else {
                    val commands = data.split(",").map { it.trimStart('/') }.toTypedArray()
                    val totalJobs = commandPairCount(commands)
                    notifier.updateRunning(
                        notificationId = foregroundNotificationId,
                        workId = workId,
                        createdAt = createdAt,
                        jobType = descriptor.jobType,
                        tenant = descriptor.tenant,
                        contentText = "Procesando 0/$totalJobs comandos"
                    )

                    val db = DatabaseProvider.getDatabase(applicationContext)
                    val repository = PrinterRepository(db.printersDAO())
                    val printers = GetAllPrinters(repository).getAll()

                    val discrimination = Discrimination(printers, applicationContext)
                    success = discrimination(commands) { current, total, command, ok ->
                        val status = if (ok) "ok" else "error"
                        notifier.updateRunning(
                            notificationId = foregroundNotificationId,
                            workId = workId,
                            createdAt = createdAt,
                            jobType = descriptor.jobType,
                            tenant = descriptor.tenant,
                            contentText = "Comando $current/$total — $command [$status]"
                        )
                    }

                    resultMessage = if (success) {
                        "Impresión completada"
                    } else {
                        // Use the detailed error summary from Discrimination
                        discrimination.errorSummary()
                    }
                }
            }
        } catch (pe: PrintException) {
            // Structured print error — use its detailed display message
            resultMessage = pe.printError.displayMessage
            PrintDiagnosticsBus.appendPersistentLog(applicationContext, "JOB_ERROR id=$workId type=PrintException log=${pe.printError.logMessage}")
            Log.e(TAG, "PrintException workId=$workId: ${pe.printError.logMessage}", pe)
            success = false
        } catch (e: Exception) {
            resultMessage = com.wanqara.posnative.printers.api.HttpErrorHandler.handle(e, "Trabajo de impresión")
            PrintDiagnosticsBus.appendPersistentLog(applicationContext, "JOB_ERROR id=$workId msg=$resultMessage")
            Log.e(TAG, "Unhandled error workId=$workId uri=$uriRaw msg=$resultMessage", e)
            success = false
        } finally {
            if (PrinterBuilder.diagnosticsListener === transportListener) {
                PrinterBuilder.diagnosticsListener = null
            }
            if (PrintDiagnosticsBus.phaseListener === phaseListener) {
                PrintDiagnosticsBus.phaseListener = null
            }
        }

        val durationMs = System.currentTimeMillis() - startedAt
        PrintDiagnosticsBus.appendPersistentLog(
            applicationContext,
            "JOB_END id=$workId success=$success dur=${durationMs}ms msg=$resultMessage"
        )

        // ── Terminal notifications ──
        if (success) {
            notifier.showSuccess(
                notificationId = terminalNotificationId,
                workId = workId,
                createdAt = createdAt,
                jobType = descriptor.jobType,
                tenant = descriptor.tenant,
                contentText = "Completado en ${durationMs}ms"
            )
        } else {
            Log.e(TAG, "Job failed: workId=$workId createdAt=$createdAt uri=$uriRaw msg=$resultMessage")
            notifier.showFailure(
                notificationId = terminalNotificationId,
                workId = workId,
                createdAt = createdAt,
                jobType = descriptor.jobType,
                tenant = descriptor.tenant,
                contentText = resultMessage,
                retryUri = uriRaw
            )
        }

        notifier.dismiss(foregroundNotificationId)

        return Result.success(
            workDataOf(
                RESULT_SUCCESS to success,
                RESULT_MESSAGE to resultMessage
            )
        )
    }

    private fun commandPairCount(commands: Array<String>): Int {
        if (commands.isEmpty()) return 0
        return commands.size / 2
    }
}
