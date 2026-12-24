package site.muyin.homeward.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class HomewardExtensionResourcesTest {

    @Test
    void anonymousRoleCoversPublicSubmitPathAsNonResourceUrl() throws Exception {
        try (var input = getClass().getResourceAsStream("/extensions/roleTemplates.yaml")) {
            assertThat(input).isNotNull();
            String yaml = new String(input.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(yaml)
                .contains("rbac.authorization.halo.run/aggregate-to-anonymous")
                .contains("/apis/public.homeward.muyin.site/v1alpha1/cases/*/clues");
        }
    }

    @Test
    void registersNotFoundFilterAsAdditionalWebFilter() throws Exception {
        try (var input = getClass().getResourceAsStream("/extensions/extension-definitions.yaml")) {
            assertThat(input).isNotNull();
            String yaml = new String(input.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(yaml)
                .contains("extensionPointName: additional-webfilter")
                .contains("className: site.muyin.homeward.filter.HomewardNotFoundWebFilter");
        }
    }

    @Test
    void notificationRecipientsUseHaloUserSelector() throws Exception {
        try (var input = getClass().getResourceAsStream("/extensions/settings.yaml")) {
            assertThat(input).isNotNull();
            String yaml = new String(input.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(yaml)
                .contains("$formkit: userSelect")
                .contains("name: recipients")
                .doesNotContain("addLabel: 添加用户");
        }
    }

    @Test
    void versionAndAiAssistResourcesAreUpdatedForOneFive() throws Exception {
        var gradleProperties = java.nio.file.Files.readString(java.nio.file.Path.of("gradle.properties"));
        assertThat(gradleProperties).contains("version=1.5.1");
        try (var plugin = getClass().getResourceAsStream("/plugin.yaml");
             var roles = getClass().getResourceAsStream("/extensions/roleTemplates.yaml");
             var settings = getClass().getResourceAsStream("/extensions/settings.yaml")) {
            assertThat(plugin).isNotNull();
            String pluginYaml = new String(plugin.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(pluginYaml).contains("version: \"1.5.1\"").contains("requires: \">=2.28.0\"");
            String roleYaml = new String(roles.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(roleYaml).contains("\"ai\"")
                .contains("/apis/public.homeward.muyin.site/v1alpha1/assist/organize");
            String settingsYaml = new String(settings.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(settingsYaml).contains("案例质检", "公开表单整理", "工作简报");
        }
    }

    @Test
    void aiSettingsUseThePublicFoundationModelSelector() throws Exception {
        try (var input = getClass().getResourceAsStream("/extensions/settings.yaml")) {
            assertThat(input).isNotNull();
            String yaml = new String(input.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(yaml)
                .contains("group: ai")
                .contains("$formkit: aiModelSelector")
                .contains("name: documentModelName")
                .contains("fileInput: true")
                .contains("- data");
        }
    }
}
