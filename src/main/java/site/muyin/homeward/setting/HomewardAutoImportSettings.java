package site.muyin.homeward.setting;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import run.halo.app.plugin.ReactiveSettingFetcher;

/** 寻亲网自动导入设置读取，服务端统一做默认值与边界钳制。 */
@Component
@RequiredArgsConstructor
public class HomewardAutoImportSettings {

    private final ReactiveSettingFetcher settingFetcher;

    public Mono<HomewardAutoImportSetting> get() {
        return settingFetcher.fetch(HomewardAutoImportSetting.GROUP, HomewardAutoImportSetting.class)
            .defaultIfEmpty(HomewardAutoImportSetting.defaults());
    }
}
