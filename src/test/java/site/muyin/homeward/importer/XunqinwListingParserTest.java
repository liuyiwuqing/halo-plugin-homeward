package site.muyin.homeward.importer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class XunqinwListingParserTest {

    @Test
    void parsesOrderedDeduplicatedDetailCards() {
        String html = """
            <html>
              <body>
                <div class="hallList">
                  <div class="hallitem">
                    <a href="/xunqin/2491.html">
                      <div class="imgBox"><img src="/seeks/x2023/1.png" class="img"><span class="labell">紧急</span></div>
                      <div class="halltit">寻找亲生父母</div>
                    </a>
                  </div>
                  <div class="hallitem">
                    <a href="/xunqin/2491.html"><div class="halltit">重复条目</div></a>
                  </div>
                  <div class="hallitem">
                    <a href="https://www.xunqinw.cn/xunqin/2490.html?from=list">
                      <div class="halltit">寻亲</div>
                    </a>
                  </div>
                  <div class="hallitem">
                    <a href="/news/36.html"><div class="halltit">资讯条目</div></a>
                  </div>
                  <div class="hallitem">
                    <a href="xunqin/2485.html">
                      <div class="halltit">家人们帮忙留意谢谢了</div>
                      <span class="labell">紧急</span>
                    </a>
                  </div>
                </div>
              </body>
            </html>
            """;

        var items = XunqinwListingParser.parse(html);

        assertThat(items).hasSize(3);
        assertThat(items.get(0).id()).isEqualTo("2491");
        assertThat(items.get(0).detailUrl())
            .isEqualTo("https://www.xunqinw.cn/xunqin/2491.html");
        assertThat(items.get(0).title()).isEqualTo("寻找亲生父母");
        assertThat(items.get(0).label()).isEqualTo("紧急");
        assertThat(items.get(1).id()).isEqualTo("2490");
        assertThat(items.get(1).title()).isEqualTo("寻亲");
        assertThat(items.get(1).label()).isNull();
        assertThat(items.get(2).id()).isEqualTo("2485");
        assertThat(items.get(2).label()).isEqualTo("紧急");
    }

    @Test
    void blankContentReturnsEmptyList() {
        assertThat(XunqinwListingParser.parse("")).isEmpty();
        assertThat(XunqinwListingParser.parse(null)).isEmpty();
    }
}
