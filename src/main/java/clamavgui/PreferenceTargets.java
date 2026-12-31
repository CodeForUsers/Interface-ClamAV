package clamavgui;

final class PreferenceTargets {
    private PreferenceTargets() {
    }

    // Normal drive scan reads driveBox; dropped paths on drive read the field.
    static String forSave(String mode, String targetFieldValue, String driveBoxValue, boolean chosenPathsActive) {
        if ("drive".equals(mode) && !chosenPathsActive) {
            return driveBoxValue == null ? "" : driveBoxValue;
        }
        return normalizedFieldTarget(targetFieldValue);
    }

    static String normalizedFieldTarget(String targetFieldValue) {
        if (targetFieldValue == null
                || targetFieldValue.isBlank()
                || targetFieldValue.equals(Messages.get("target.noFile"))
                || targetFieldValue.equals(Messages.get("target.noFolder"))) {
            return "";
        }
        return targetFieldValue;
    }
}