package ir.harraf.app.ui

enum class SetupStep { MICROPHONE, CODE, SERVICE, TRY }

data class SetupStatus(val micGranted: Boolean, val codeSaved: Boolean, val serviceOn: Boolean) {
    /** The first step that still needs the user. */
    val current: SetupStep
        get() = when {
            !micGranted -> SetupStep.MICROPHONE
            !codeSaved -> SetupStep.CODE
            !serviceOn -> SetupStep.SERVICE
            else -> SetupStep.TRY
        }

    fun isDone(step: SetupStep): Boolean = when (step) {
        SetupStep.MICROPHONE -> micGranted
        SetupStep.CODE -> codeSaved
        SetupStep.SERVICE -> serviceOn
        SetupStep.TRY -> false
    }
}
