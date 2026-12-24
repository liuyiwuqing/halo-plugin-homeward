package site.muyin.homeward.importer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class XunqinwFoundDetectorTest {

    @Test
    void detectsExplicitCompletionKeywordsInDetailAndListing() {
        assertThat(XunqinwFoundDetector.isFoundDetail(
            "<html><body><h1 class=\"traceTitle\">邵阳寻亲：已找到家人</h1></body></html>"))
            .isTrue();
        assertThat(XunqinwFoundDetector.isFoundDetail(
            "<html><body><div class=\"botmes\">感谢大家，孩子已回家。</div></body></html>"))
            .isTrue();
        assertThat(XunqinwFoundDetector.isFoundDetail(
            "<html><head><title>寻亲成功 - 寻亲网</title></head><body></body></html>"))
            .isTrue();
        assertThat(XunqinwFoundDetector.isFoundDetail(
            "<html><head><meta name=\"description\" content=\"已经找到亲人\"></head></html>"))
            .isTrue();
        assertThat(XunqinwFoundDetector.isFoundListing("寻找亲生父母", "已找到")).isTrue();
        assertThat(XunqinwFoundDetector.isFoundListing("已结案", null)).isTrue();
        assertThat(XunqinwFoundDetector.isFoundText("已 找 到")).isTrue();
    }

    @Test
    void helpSeekingPhrasesAreNotTreatedAsFound() {
        assertThat(XunqinwFoundDetector.isFoundText("希望能找到家人")).isFalse();
        assertThat(XunqinwFoundDetector.isFoundText("如能帮我找到家人，万分感谢")).isFalse();
        assertThat(XunqinwFoundDetector.isFoundText("一直没有找到，还在寻找中")).isFalse();
        assertThat(XunqinwFoundDetector.isFoundListing("寻找亲生父母", "紧急")).isFalse();
        assertThat(XunqinwFoundDetector.isFoundDetail("""
            <html>
              <body>
                <h1 class="traceTitle">邵阳寻亲：寻找亲生父母</h1>
                <div class="botmes">
                  <p class="missdetail">本人于1992年前后被人抱走，一直想找到家人。</p>
                </div>
              </body>
            </html>
            """)).isFalse();
    }
}
