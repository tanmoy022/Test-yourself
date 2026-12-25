package com.example.data.model

enum class AppThemeMode(
    val displayName: String,
    val subtitle: String,
    val storageKey: String
) {
    BLACK_WHITE(
        displayName = "Black + White",
        subtitle = "Default monochrome precision",
        storageKey = "black_white"
    ),
    BLACK_LAVENDER(
        displayName = "Black + Lavender",
        subtitle = "Obsidian dark with violet highlights",
        storageKey = "black_lavender"
    ),
    DARK_BABY_PINK(
        displayName = "Dark Baby Pink",
        subtitle = "Deep charcoal with soft rose pink",
        storageKey = "dark_baby_pink"
    );

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: BLACK_WHITE
    }
}

enum class UniversityCode(val displayName: String, val shortName: String) {
    CU("Chittagong University", "CU"),
    GST("GST Cluster Universities", "GST"),
    GENERAL("General Admission Prep", "General");

    companion object {
        fun fromName(name: String?): UniversityCode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: GENERAL
    }
}

enum class QuestionOrigin(val displayLabel: String) {
    AUTHENTIC_PAST("Authentic Past"),
    AI_GENERATED("AI Generated"),
    SCANNED_EXTRACTED("Scanned OCR"),
    USER_CREATED("User Created");

    companion object {
        fun fromName(name: String?): QuestionOrigin =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: USER_CREATED
    }
}

enum class VerificationStatus(val displayLabel: String) {
    VERIFIED("Verified"),
    NEEDS_MANUAL_REVIEW("Needs Manual Review"),
    UNVERIFIED("Unverified"),
    CONFLICTING("Conflicting Sources");

    companion object {
        fun fromName(name: String?): VerificationStatus =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NEEDS_MANUAL_REVIEW
    }
}

enum class ReviewStatus(val displayLabel: String) {
    PENDING("Pending Review"),
    APPROVED("Approved"),
    REJECTED("Rejected");

    companion object {
        fun fromName(name: String?): ReviewStatus =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: PENDING
    }
}

enum class ArchiveStatus(val displayLabel: String) {
    COMPLETE("Complete"),
    PARTIAL("Partial"),
    NOT_AVAILABLE("Not Available");

    companion object {
        fun fromName(name: String?): ArchiveStatus =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NOT_AVAILABLE
    }
}

enum class QuestionType(val displayLabel: String) {
    MCQ("MCQ (4 Options)"),
    FACT("GK Fact"),
    DEFINITION("Definition"),
    HISTORICAL("Historical Event"),
    DATE_YEAR("Date / Year"),
    STATISTIC("Statistic"),
    TABLE("Table Data"),
    COMPREHENSION("Paragraph / Concept");

    companion object {
        fun fromName(name: String?): QuestionType =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MCQ
    }
}

enum class DurationMode(val displayLabel: String) {
    OFFICIAL_AUTO("Official Proportional (Auto)"),
    MANUAL_PRACTICE("Manual Override (Practice)")
}

enum class MockSourceMode(val displayLabel: String) {
    AUTHENTIC_ONLY("Authentic Past Questions Only"),
    AI_PRACTICE_ONLY("AI-Generated Practice Only"),
    MIXED_LABELED("Mixed (Origin Labeled)")
}
