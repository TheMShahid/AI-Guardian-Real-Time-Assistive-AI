package org.aiguardian.mobile

/**
 * Natural spoken guidance from detector labels and visual cues.
 * Proximity is an uncalibrated visual estimate, never a physical distance.
 * An unobserved camera sector is not proof of a clear or safe walking path.
 */
object SpeechLocalizer {
    private val urduLabels = mapOf(
        "person" to "شخص", "bicycle" to "سائیکل", "car" to "گاڑی",
        "motorcycle" to "موٹر سائیکل", "airplane" to "ہوائی جہاز",
        "bus" to "بس", "train" to "ٹرین", "truck" to "ٹرک",
        "boat" to "کشتی", "traffic light" to "ٹریفک سگنل",
        "fire hydrant" to "فائر ہائیڈرینٹ", "stop sign" to "اسٹاپ سائن",
        "parking meter" to "پارکنگ میٹر", "bench" to "بینچ",
        "bird" to "پرندہ", "cat" to "بلی", "dog" to "کتا",
        "horse" to "گھوڑا", "sheep" to "بھیڑ", "cow" to "گائے",
        "elephant" to "ہاتھی", "bear" to "ریچھ", "zebra" to "زیبرا",
        "giraffe" to "زرافہ", "backpack" to "بیگ", "umbrella" to "چھتری",
        "handbag" to "ہینڈ بیگ", "tie" to "ٹائی", "suitcase" to "سوٹ کیس",
        "frisbee" to "فریسبی", "skis" to "اسکیز", "snowboard" to "سنوبورڈ",
        "sports ball" to "گیند", "kite" to "پتنگ", "baseball bat" to "بیس بال بیٹ",
        "baseball glove" to "بیس بال گلَو", "skateboard" to "اسکیٹ بورڈ",
        "surfboard" to "سرف بورڈ", "tennis racket" to "ٹینس ریکیٹ",
        "bottle" to "بوتل", "wine glass" to "گلاس", "cup" to "کپ",
        "fork" to "کانٹا", "knife" to "چھری", "spoon" to "چمچ",
        "bowl" to "پیالہ", "banana" to "کیلا", "apple" to "سیب",
        "sandwich" to "سینڈوچ", "orange" to "سنگترہ", "broccoli" to "بروکلی",
        "carrot" to "گاجر", "hot dog" to "ہاٹ ڈاگ", "pizza" to "پیزا",
        "donut" to "ڈونٹ", "cake" to "کیک", "chair" to "کرسی",
        "couch" to "صوفہ", "potted plant" to "گملے والا پودا",
        "bed" to "بستر", "dining table" to "میز", "toilet" to "ٹوائلٹ",
        "tv" to "ٹیلی ویژن", "laptop" to "لیپ ٹاپ", "mouse" to "کمپیوٹر ماؤس",
        "remote" to "ریموٹ", "keyboard" to "کی بورڈ", "cell phone" to "موبائل فون",
        "microwave" to "مائیکرو ویو", "oven" to "اوون", "toaster" to "ٹوسٹر",
        "sink" to "سنک", "refrigerator" to "فریج", "book" to "کتاب",
        "clock" to "گھڑی", "vase" to "گلدان", "scissors" to "قینچی",
        "teddy bear" to "ٹیڈی بیئر", "hair drier" to "ہیئر ڈرائر",
        "toothbrush" to "دانتوں کا برش"
    )

    private val pashtoLabels = mapOf(
        "person" to "شخص", "bicycle" to "بایسکل", "car" to "موټر",
        "motorcycle" to "موټرسایکل", "airplane" to "الوتکه", "bus" to "بس",
        "train" to "اورګاډی", "truck" to "لارۍ", "boat" to "کښتۍ",
        "bird" to "مرغه", "cat" to "پیشو", "dog" to "سپی",
        "horse" to "آس", "backpack" to "بکس", "umbrella" to "چترۍ",
        "bottle" to "بوتل", "cup" to "پیاله", "banana" to "کېله",
        "apple" to "مڼه", "chair" to "څوکۍ", "couch" to "سوفه",
        "bed" to "کټ", "dining table" to "د ډوډۍ مېز",
        "toilet" to "تشناب", "tv" to "تلویزیون", "laptop" to "لېپټاپ",
        "cell phone" to "ګرځنده ټیلیفون", "book" to "کتاب", "clock" to "ساعت"
    )

    private fun directionPhrase(direction: String, language: String): String {
        return when (language) {
            "Urdu (Pakistan)" -> when (direction) {
                "front-left" -> "آپ کے آگے بائیں جانب"
                "front-right" -> "آپ کے آگے دائیں جانب"
                "left" -> "آپ کے بائیں جانب"
                "right" -> "آپ کے دائیں جانب"
                else -> "آپ کے عین سامنے"
            }
            "Pashto (Afghanistan)" -> when (direction) {
                "front-left" -> "ستاسو مخې ته چپ لوري ته"
                "front-right" -> "ستاسو مخې ته ښي لوري ته"
                "left" -> "ستاسو چپ لوري ته"
                "right" -> "ستاسو ښي لوري ته"
                else -> "ستاسو مخې ته"
            }
            else -> when (direction) {
                "front-left" -> "ahead and to your left"
                "front-right" -> "ahead and to your right"
                "left" -> "on your left"
                "right" -> "on your right"
                else -> "straight ahead"
            }
        }
    }

    fun localize(
        label: String,
        direction: String,
        language: String,
        distanceText: String? = null
    ): String {
        val normalizedLabel = label.trim().lowercase()
        val base = when (language) {
            "Urdu (Pakistan)" -> {
                val name = urduLabels[normalizedLabel] ?: label
                "${directionPhrase(direction, language)} $name موجود ہے۔"
            }
            "Pashto (Afghanistan)" -> {
                val name = pashtoLabels[normalizedLabel] ?: label
                "${directionPhrase(direction, language)} $name شتون لري."
            }
            else -> "There is a $label ${directionPhrase(direction, language)}."
        }
        if (distanceText.isNullOrBlank()) {
            val unavailableSentence = when (language) {
                "Urdu (Pakistan)" -> " اس چیز کا اندازاً فاصلہ ابھی معلوم نہیں ہو سکا۔"
                "Pashto (Afghanistan)" -> " د دې شي اټکلی واټن اوس نه دی معلوم."
                else -> " Distance estimate is currently unavailable."
            }
            return base + unavailableSentence
        }

        val distanceSentence = when (language) {
            "Urdu (Pakistan)" -> " اندازاً فاصلہ $distanceText ہے۔"
            "Pashto (Afghanistan)" -> " اټکلی واټن $distanceText دی."
            else -> " Estimated distance: $distanceText."
        }
        return base + distanceSentence
    }

    fun localizeObstacle(
        label: String,
        direction: String,
        apparentProximity: String,
        language: String,
        appearsToApproach: Boolean = false,
        distanceText: String? = null
    ): String {
        val normalizedLabel = label.trim().lowercase()
        val name = when (language) {
            "Urdu (Pakistan)" -> urduLabels[normalizedLabel] ?: label
            "Pashto (Afghanistan)" -> pashtoLabels[normalizedLabel] ?: label
            else -> label
        }
        val directionText = directionPhrase(direction, language)
        val distanceSentence = if (!distanceText.isNullOrBlank()) {
            when (language) {
                "Urdu (Pakistan)" -> " اندازاً فاصلہ $distanceText ہے۔"
                "Pashto (Afghanistan)" -> " اټکلی واټن $distanceText دی."
                else -> " Estimated distance: $distanceText."
            }
        } else {
            when (language) {
                "Urdu (Pakistan)" -> " درست فاصلہ معلوم نہیں۔"
                "Pashto (Afghanistan)" -> " کره واټن نه دی معلوم."
                else -> " Exact distance is unknown."
            }
        }

        if (appearsToApproach) {
            return when (language) {
                "Urdu (Pakistan)" ->
                    "توجہ دیں! $directionText $name کا سائز بڑھتا دکھائی دے رہا ہے، یعنی یہ قریب آتا ہوا ہو سکتا ہے۔$distanceSentence براہِ کرم رک جائیں اور راستہ خود چیک کریں۔"
                "Pashto (Afghanistan)" ->
                    "پام وکړئ! $name ستاسو $directionText لوی ښکاري او ښايي رانږدې کېږي.$distanceSentence مهرباني وکړئ ودرېږئ او لاره وګورئ."
                else ->
                    "Attention. The $name appears to be getting closer, $directionText.$distanceSentence Please stop and check your path."
            }
        }

        return when (apparentProximity) {
            "very-close-looking" -> when (language) {
                "Urdu (Pakistan)" ->
                    "احتیاط! $directionText $name قریب دکھائی دے رہی ہے۔$distanceSentence براہِ کرم رکیں اور آگے بڑھنے سے پہلے راستہ دیکھ لیں۔"
                "Pashto (Afghanistan)" ->
                    "احتیاط، $name ستاسو $directionText ډېر نږدې ښکاري.$distanceSentence مهرباني وکړئ ودرېږئ او لاره وګورئ."
                else ->
                    "Caution. The $name appears very close, $directionText.$distanceSentence Please stop and check the way ahead."
            }
            "close-looking" -> when (language) {
                "Urdu (Pakistan)" ->
                    "$directionText $name نظر آ رہی ہے اور نسبتاً قریب دکھائی دیتی ہے۔$distanceSentence آگے بڑھنے سے پہلے احتیاط کریں۔"
                "Pashto (Afghanistan)" ->
                    "$name ستاسو $directionText ښکاري او نسبتاً نږدې برېښي.$distanceSentence مخکې له تګ څخه لاره وګورئ."
                else ->
                    "The $name is $directionText and appears relatively close.$distanceSentence Check the path before moving."
            }
            else -> when (language) {
                "Urdu (Pakistan)" ->
                    "$directionText $name نظر آ رہی ہے۔$distanceSentence"
                "Pashto (Afghanistan)" ->
                    "$name ستاسو $directionText ښکاري.$distanceSentence"
                else ->
                    "The $name is visible $directionText.$distanceSentence"
            }
        }
    }

    fun localizeNoObjectsDetected(language: String): String {
        return when (language) {
            "Urdu (Pakistan)" ->
                "کیمرہ اس وقت کسی معاونت یافتہ چیز کی قابلِ اعتماد شناخت نہیں کر پا رہا۔ کیمرہ آہستہ سے مختلف زاویے پر کریں اور اردگرد خود بھی احتیاط سے دیکھیں۔ یہ راستہ محفوظ ہونے کی تصدیق نہیں ہے۔"
            "Pashto (Afghanistan)" ->
                "کمره دا مهال د ملاتړ وړ شی په ډاډه توګه نه شي پېژندلی. کمره ورو بلې زاویې ته واړوئ او شاوخوا چاپېریال هم په احتیاط وګورئ. دا د لارې د خوندي‌والي تصدیق نه دی."
            else ->
                "I can't confidently identify a supported object in this view right now. Slowly adjust the camera and check your surroundings. This does not mean the path is clear or safe."
        }
    }

    fun localizeUnobservedSector(sector: String, language: String): String {
        return when (language) {
            "Urdu (Pakistan)" -> when (sector) {
                "left" -> "کیمرے نے بائیں جانب کوئی معاونت یافتہ رکاوٹ شناخت نہیں کی۔ اس کا مطلب یہ نہیں کہ راستہ خالی یا محفوظ ہے۔ آگے بڑھنے سے پہلے راستہ چیک کریں۔"
                "right" -> "کیمرے نے دائیں جانب کوئی معاونت یافتہ رکاوٹ شناخت نہیں کی۔ اس کا مطلب یہ نہیں کہ راستہ خالی یا محفوظ ہے۔ آگے بڑھنے سے پہلے راستہ چیک کریں۔"
                else -> "کیمرے نے سامنے کوئی معاونت یافتہ رکاوٹ شناخت نہیں کی۔ اس کا مطلب یہ نہیں کہ راستہ خالی یا محفوظ ہے۔ آگے بڑھنے سے پہلے راستہ چیک کریں۔"
            }
            "Pashto (Afghanistan)" -> when (sector) {
                "left" -> "کمرې په چپ لوري کې د ملاتړ وړ خنډ ونه پېژاند. دا د لارې د خلاصون یا خوندي‌والي معنا نه لري. مخکې له تګ څخه لاره وګورئ."
                "right" -> "کمرې په ښي لوري کې د ملاتړ وړ خنډ ونه پېژاند. دا د لارې د خلاصون یا خوندي‌والي معنا نه لري. مخکې له تګ څخه لاره وګورئ."
                else -> "کمرې مخې ته د ملاتړ وړ خنډ ونه پېژاند. دا د لارې د خلاصون یا خوندي‌والي معنا نه لري. مخکې له تګ څخه لاره وګورئ."
            }
            else -> when (sector) {
                "left" -> "No supported obstacle was detected on your left. This does not mean the route is clear or safe. Check the way before moving."
                "right" -> "No supported obstacle was detected on your right. This does not mean the route is clear or safe. Check the way before moving."
                else -> "No supported obstacle was detected ahead. This does not mean the route is clear or safe. Check the way before moving."
            }
        }
    }
}
