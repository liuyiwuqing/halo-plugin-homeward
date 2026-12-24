package site.muyin.homeward.setting;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HomewardAutoImportSettingTest {

    @Test
    void defaultsAreDisabledWithSafeLimits() {
        var setting = HomewardAutoImportSetting.defaults();

        assertThat(setting.enabledOrDefault()).isFalse();
        assertThat(setting.intervalMinutesOrDefault()).isEqualTo(60);
        assertThat(setting.maxPerRunOrDefault()).isEqualTo(5);
        assertThat(setting.autoPublishOrDefault()).isFalse();
    }

    @Test
    void storedBoundsAreClampedAndNullsFallBackToDefaults() {
        var setting = new HomewardAutoImportSetting();

        assertThat(setting.intervalMinutesOrDefault()).isEqualTo(60);
        assertThat(setting.maxPerRunOrDefault()).isEqualTo(5);

        setting.setIntervalMinutes(1);
        setting.setMaxPerRun(0);
        assertThat(setting.intervalMinutesOrDefault()).isEqualTo(5);
        assertThat(setting.maxPerRunOrDefault()).isEqualTo(1);

        setting.setIntervalMinutes(20000);
        setting.setMaxPerRun(99);
        assertThat(setting.intervalMinutesOrDefault()).isEqualTo(10080);
        assertThat(setting.maxPerRunOrDefault()).isEqualTo(20);

        setting.setEnabled(true);
        setting.setAutoPublish(true);
        assertThat(setting.enabledOrDefault()).isTrue();
        assertThat(setting.autoPublishOrDefault()).isTrue();
    }
}
