package org.aiguardian.mobile

import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechLocalizerEmptySceneTest {
    @Test
    fun englishEmptyViewMessageDoesNotClaimPathIsSafe() {
        val message = SpeechLocalizer.localizeNoObjectsDetected("English (US)")
        assertTrue(message.contains("can't confidently identify"))
        assertTrue(message.contains("does not mean the path is clear or safe"))
        assertTrue(message.contains("safe"))
    }

    @Test
    fun urduEmptyViewMessageIncludesSafetyLimitation() {
        val message = SpeechLocalizer.localizeNoObjectsDetected("Urdu (Pakistan)")
        assertTrue(message.contains("قابلِ اعتماد شناخت"))
        assertTrue(message.contains("محفوظ ہونے کی تصدیق نہیں"))
    }

    @Test
    fun emptyDetectorFeedbackDoesNotClaimTheSceneIsEmptyOrSafe() {
        val english = SpeechLocalizer.localizeNoObjectsDetected("English (US)")
        val urdu = SpeechLocalizer.localizeNoObjectsDetected("Urdu (Pakistan)")
        val pashto = SpeechLocalizer.localizeNoObjectsDetected("Pashto (Afghanistan)")

        assertTrue(english.contains("can't confidently identify"))
        assertTrue(english.contains("not mean the path is clear or safe"))
        assertTrue(urdu.contains("قابلِ اعتماد شناخت"))
        assertTrue(pashto.contains("په ډاډه توګه"))
    }
}
