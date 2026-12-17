package ir.harraf.app.ui

/** What changes the setup steps on this phone. */
data class Device(
    /** Android 13 and later block accessibility access for apps installed from a file, until the user allows it. */
    val mayBeRestricted: Boolean,
    /** Includes Redmi and Poco. These phones hide the settings and stop apps in the background. */
    val xiaomi: Boolean,
) {
    companion object {
        fun of(sdk: Int, manufacturer: String) = Device(
            mayBeRestricted = sdk >= 33,
            xiaomi = manufacturer.equals("Xiaomi", ignoreCase = true),
        )
    }
}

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
