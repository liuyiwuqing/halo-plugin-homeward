package site.muyin.homeward.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import org.junit.jupiter.api.Test;
import site.muyin.homeward.enums.CaseStatus;

class XunqinwMissingPersonPageResolverTest {

    private static final String DETAIL_HTML = """
        <html>
          <head>
            <title>邵阳寻亲：寻找亲生父母(邓海) - 湖南邵阳寻亲网</title>
            <meta name="description" content="湖南邵阳寻亲：寻找亲生父母(邓海)">
          </head>
          <body>
            <h1 class="traceTitle">邵阳寻亲：寻找亲生父母</h1>
            <div class="topmes">
              <img src="/seeks/x2023/51797677908.png" class="itemimg" alt="寻亲网：寻找邓海">
              <div class="mesbox">
                <p class="mes"><span class="mestit">姓名：</span><span class="mesdetail">邓海</span></p>
                <p class="mes"><span class="mestit">性别：</span><span class="mesdetail">男</span></p>
                <p class="mes"><span class="mestit">年龄：</span><span class="mesdetail">34岁</span></p>
                <p class="mes"><span class="mestit">身高：</span><span class="mesdetail">170CM</span></p>
                <p class="mes addmes"><span class="mestit">失踪日期：</span><span class="mesdetail">1992-01-10</span></p>
                <p class="mes addmes"><span class="mestit">籍贯：</span><span class="mesdetail">湖南-邵阳</span></p>
                <p class="mes addmes"><span class="mestit">失踪地点：</span><span class="mesdetail">湖南省邵东市廉桥镇自己家边上</span></p>
              </div>
            </div>
            <div class="picList">
              <img src="/seeks/x2023/photo-2.png" alt="寻找邓海照片二">
              <img src="/home/img/code.png" class="codeimg" alt="微信扫码立即发布">
              <img src="/home/img/iwkefu.jpg" alt="找人平台客服微信">
              <img src="/seeks/default.png" alt="默认占位图">
            </div>
            <div class="botmes">
              <p class="bottitle">失踪经过：</p>
              <p class="missdetail">本人于1992年前后在湖南省邵东市廉桥镇自己家边上被人抱走。</p>
            </div>
            <div class="slides">
              <img src="/home/img/code.png" alt="在线寻人启事、找人平台/网信息登记二维码入口">
              <img src="/home/img/iwkefu.jpg" alt="找人平台客服微信">
              <img src="/tutu.png" alt="备案图标">
            </div>
          </body>
        </html>
        """;

    @Test
    void recognizesOnlyOfficialXunqinwDetailUrls() {
        assertThat(XunqinwMissingPersonPageResolver.detailId(
            "https://www.xunqinw.cn/xunqin/2491.html")).hasValue("2491");
        assertThat(XunqinwMissingPersonPageResolver.detailId(
            "http://xunqinw.cn/xunqin/2491.html?from=list")).hasValue("2491");
        assertThat(XunqinwMissingPersonPageResolver.detailId(
            "https://www.xunqinw.cn/xunqin/2491.html#top")).hasValue("2491");
        assertThat(XunqinwMissingPersonPageResolver.detailId(
            "https://example.org/xunqin/2491.html")).isEmpty();
        assertThat(XunqinwMissingPersonPageResolver.detailId(
            "https://www.xunqinw.cn/xunqin?type=最新发布&page=1")).isEmpty();
        assertThat(XunqinwMissingPersonPageResolver.detailId(
            "https://www.xunqinw.cn/news/2491.html")).isEmpty();
    }

    @Test
    void normalizesDetailPageIntoReviewablePreview() {
        URI source = URI.create("https://www.xunqinw.cn/xunqin/2491.html");
        String enriched = XunqinwMissingPersonPageResolver.enrich(source, DETAIL_HTML);

        var preview = new CaseImportParser(new ObjectMapper()).parse(enriched, source.toString());
        var data = preview.getCaseData();

        assertThat(data.getTitle()).isEqualTo("邵阳寻亲：寻找亲生父母");
        assertThat(data.getPersonName()).isEqualTo("邓海");
        assertThat(data.getGender()).isEqualTo("男");
        assertThat(data.getCurrentAge()).isEqualTo(34);
        assertThat(data.getPhysicalFeatures()).isEqualTo("170CM");
        assertThat(data.getMissingDate()).isEqualTo("1992-01-10");
        assertThat(data.getHometown()).isEqualTo("湖南-邵阳");
        assertThat(data.getMissingLocation()).isEqualTo("湖南省邵东市廉桥镇自己家边上");
        assertThat(data.getDescription()).isEqualTo("本人于1992年前后在湖南省邵东市廉桥镇自己家边上被人抱走。");
        assertThat(data.getCoverImage())
            .isEqualTo("https://www.xunqinw.cn/seeks/x2023/51797677908.png");
        assertThat(data.getGallery())
            .containsExactly("https://www.xunqinw.cn/seeks/x2023/photo-2.png");
        assertThat(data.getSourceName()).isEqualTo("寻亲网");
        assertThat(data.getSourceUrl()).isEqualTo(source.toString());
        assertThat(data.getStatus()).isEqualTo(CaseStatus.DRAFT);
    }

    @Test
    void defaultAvatarIsNotUsedAsCoverOrGallery() {
        URI source = URI.create("https://www.xunqinw.cn/xunqin/2490.html");
        String html = """
            <html>
              <body>
                <h1 class="traceTitle">寻找亲人</h1>
                <div class="topmes">
                  <img src="/seeks/default.png" class="itemimg" alt="默认图">
                  <div class="mesbox">
                    <p class="mes"><span class="mestit">姓名：</span><span class="mesdetail">刘粟航</span></p>
                  </div>
                </div>
                <div class="picList"><img src="/seeks/default.png" alt="默认占位图"></div>
              </body>
            </html>
            """;

        String enriched = XunqinwMissingPersonPageResolver.enrich(source, html);
        var data = new CaseImportParser(new ObjectMapper())
            .parse(enriched, source.toString()).getCaseData();

        assertThat(data.getPersonName()).isEqualTo("刘粟航");
        assertThat(data.getCoverImage()).isNull();
        assertThat(data.getGallery()).isEmpty();
    }

    @Test
    void unrelatedUrlReturnsOriginalContent() {
        String content = "<html><body>其他网站内容</body></html>";
        URI source = URI.create("https://example.org/xunqin/2491.html");

        assertThat(XunqinwMissingPersonPageResolver.enrich(source, content)).isEqualTo(content);
        assertThat(XunqinwMissingPersonPageResolver.isXunqinwDetail(source)).isFalse();
        assertThat(XunqinwMissingPersonPageResolver.isXunqinwDetail(
            URI.create("https://www.xunqinw.cn/xunqin/2491.html"))).isTrue();
    }
}
