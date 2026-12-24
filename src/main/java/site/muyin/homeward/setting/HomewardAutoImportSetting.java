package site.muyin.homeward.setting;

import lombok.Data;

@Data
public class HomewardAutoImportSetting {

    public static final String GROUP = "autoImport";

    public static final int DEFAULT_INTERVAL_MINUTES = 60;

    public static final int MIN_INTERVAL_MINUTES = 5;

    public static final int MAX_INTERVAL_MINUTES = 10080;

    public static final int DEFAULT_MAX_PER_RUN = 5;

    public static final int MIN_MAX_PER_RUN = 1;

    public static final int MAX_MAX_PER_RUN = 20;

    private Boolean enabled;

    private Integer intervalMinutes;

    private Integer maxPerRun;

    private Boolean autoPublish;

    public static HomewardAutoImportSetting defaults() {
        var setting = new HomewardAutoImportSetting();
        setting.setEnabled(false);
        setting.setIntervalMinutes(DEFAULT_INTERVAL_MINUTES);
        setting.setMaxPerRun(DEFAULT_MAX_PER_RUN);
        setting.setAutoPublish(false);
        return setting;
    }

    public boolean enabledOrDefault() {
        return Boolean.TRUE.equals(enabled);
    }

    public int intervalMinutesOrDefault() {
        return clamp(intervalMinutes, MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES,
            DEFAULT_INTERVAL_MINUTES);
    }

    public int maxPerRunOrDefault() {
        return clamp(maxPerRun, MIN_MAX_PER_RUN, MAX_MAX_PER_RUN, DEFAULT_MAX_PER_RUN);
    }

    public boolean autoPublishOrDefault() {
        return Boolean.TRUE.equals(autoPublish);
    }

    private static int clamp(Integer value, int min, int max, int fallback) {
        if (value == null) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }
}
