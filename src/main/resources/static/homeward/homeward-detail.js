(function () {
  const { API, fetchJson, escapeHtml, safeUrl, bindImageFallback, mountClues } = window.Homeward;
  document.addEventListener('DOMContentLoaded', () => {
    const root = document.getElementById('homeward-case-content');
    if (!root) return;
    bindImageFallback(root);
    const back = root.querySelector('[data-homeward-back]');
    const incoming = new URLSearchParams(window.location.search);
    const context = new URLSearchParams();
    const keyword = (incoming.get('keyword') || '').trim();
    const gender = (incoming.get('gender') || '').trim();
    const page = incoming.get('page') || '';
    if (keyword) context.set('keyword', keyword);
    if (gender) context.set('gender', gender);
    if (/^\d+$/.test(page) && Number.isSafeInteger(Number(page)) && Number(page) > 1)
      context.set('page', page);
    if (back) back.href = '/homeward' + (context.size ? '?' + context : '');
    const url = safeUrl(root.dataset.caseUrl);
    const title = root.dataset.caseTitle;
    const copy = root.querySelector('[data-homeward-copy]');
    const copyTextButton = root.querySelector('[data-homeward-copy-text]');
    const share = root.querySelector('[data-homeward-share]');
    const message = root.querySelector('[data-homeward-share-message]');
    const manual = root.querySelector('[data-homeward-manual-copy]');
    const manualText = root.querySelector('[data-homeward-manual-text]');
    function manualCopy() {
      manual.hidden = false;
      const input = manual.querySelector('input');
      input.value = url;
      input.focus();
      input.select();
      message.textContent = '请手动复制下方链接。';
    }
    function shareTextContent() {
      const person = (root.dataset.casePerson || '').trim();
      const missingDate = (root.dataset.caseMissingDate || '').trim();
      const location = (root.dataset.caseLocation || '').trim();
      const summary = (root.dataset.caseSummary || '').trim();
      const lines = [`【寻亲信息】${title || '寻亲档案'}`];
      if (person) lines.push(`姓名：${person}`);
      if (missingDate) lines.push(`失踪时间：${missingDate}`);
      if (location) lines.push(`失踪地点：${location}`);
      if (summary) lines.push(`情况摘要：${summary}`);
      lines.push('请留意并转发，帮助 TA 早日回家。');
      if (url) lines.push(`查看档案：${url}`);
      return lines.join('\n');
    }
    function manualCopyText(text) {
      if (!manualText) {
        message.textContent = '复制失败，请手动复制转发文案：' + text;
        return;
      }
      manualText.hidden = false;
      const input = manualText.querySelector('textarea');
      input.value = text;
      input.focus();
      input.select();
      message.textContent = '请手动复制下方转发文案。';
    }
    if (copyTextButton) {
      copyTextButton.addEventListener('click', async () => {
        const text = shareTextContent();
        try {
          if (!navigator.clipboard?.writeText) {
            manualCopyText(text);
            return;
          }
          await navigator.clipboard.writeText(text);
          if (manualText) manualText.hidden = true;
          message.textContent = '转发文案已复制。';
        } catch {
          manualCopyText(text);
        }
      });
    }
    const qrToggle = root.querySelector('[data-homeward-qr-toggle]');
    const qrRegion = root.querySelector('[data-homeward-qr]');
    function closeQr() {
      qrRegion.hidden = true;
      qrToggle.setAttribute('aria-expanded', 'false');
      qrToggle.textContent = '显示二维码';
      qrToggle.focus();
    }
    qrToggle.addEventListener('click', () => {
      if (!qrRegion.hidden) {
        closeQr();
        return;
      }
      try {
        if (!url || typeof window.qrcode !== 'function') throw new Error('QR encoder unavailable');
        const qr = window.qrcode(0, 'M');
        // URL serialization keeps Unicode domain/path bytes deterministic for scanner clients.
        qr.addData(new URL(url, window.location.origin).href, 'Byte');
        qr.make();
        const image = qrRegion.querySelector('[data-homeward-qr-image]');
        // The pinned local encoder generates only SVG geometry; no case text enters the markup.
        image.innerHTML = qr.createSvgTag({ cellSize: 4, margin: 16, scalable: true });
        const svg = image.querySelector('svg');
        svg.setAttribute('role', 'img');
        svg.setAttribute('aria-label', '这份寻亲档案的二维码');
        qrRegion.hidden = false;
        qrToggle.setAttribute('aria-expanded', 'true');
        qrToggle.textContent = '收起二维码';
        message.textContent = '二维码已显示，可扫码查看这份档案。';
      } catch {
        qrRegion.hidden = true;
        qrToggle.setAttribute('aria-expanded', 'false');
        manualCopy();
        message.textContent = '二维码生成失败，链接可能过长。请复制下方链接后分享。';
      }
    });
    root.querySelector('[data-homeward-qr-close]').addEventListener('click', closeQr);
    copy.addEventListener('click', async () => {
      if (!url) {
        message.textContent = '档案链接暂时不可用，请复制浏览器地址。';
        return;
      }
      try {
        if (!navigator.clipboard?.writeText) {
          manualCopy();
          return;
        }
        await navigator.clipboard.writeText(url);
        manual.hidden = true;
        message.textContent = '档案链接已复制。';
      } catch {
        manualCopy();
      }
    });
    if (typeof navigator.share === 'function') {
      share.hidden = false;
      share.addEventListener('click', async () => {
        if (!url) {
          manualCopy();
          return;
        }
        share.disabled = true;
        try {
          await navigator.share({
            title,
            text: '请留意这份寻亲档案，分享前核对来源与更新时间。',
            url,
          });
          message.textContent = '已完成系统分享。';
        } catch (error) {
          if (error.name === 'AbortError') message.textContent = '已取消分享。';
          else {
            manualCopy();
            message.textContent = '系统分享未完成，请复制链接后分享。';
          }
        } finally {
          share.disabled = false;
        }
      });
    }

    const lightbox = document.querySelector('[data-homeward-lightbox]');
    if (lightbox) {
      const lightboxImage = lightbox.querySelector('[data-homeward-lightbox-image]');
      const lightboxCaption = lightbox.querySelector('[data-homeward-lightbox-caption]');
      const lightboxClose = lightbox.querySelector('[data-homeward-lightbox-close]');
      const lightboxPrev = lightbox.querySelector('[data-homeward-lightbox-prev]');
      const lightboxNext = lightbox.querySelector('[data-homeward-lightbox-next]');
      const lightboxBackdrop = lightbox.querySelector('[data-homeward-lightbox-backdrop]');
      const photoLinks = Array.from(
        new Set([
          ...root.querySelectorAll('.homeward-case-photos a[href]'),
          ...root.querySelectorAll('[data-homeward-photo]'),
        ]),
      ).filter((anchor) => anchor.querySelector('img'));
      const photos = photoLinks.map((anchor) => {
        const image = anchor.querySelector('img');
        return {
          src: image.getAttribute('src') || anchor.getAttribute('href') || '',
          caption: image.getAttribute('alt') || '寻亲档案照片',
          trigger: anchor,
        };
      });
      let current = 0;
      function showPhoto(index) {
        if (!photos.length) return;
        current = (index + photos.length) % photos.length;
        const photo = photos[current];
        lightboxImage.src = photo.src;
        lightboxImage.alt = photo.caption;
        lightboxCaption.textContent =
          photos.length > 1 ? `${photo.caption}（${current + 1} / ${photos.length}）` : photo.caption;
        if (lightboxPrev) lightboxPrev.hidden = photos.length <= 1;
        if (lightboxNext) lightboxNext.hidden = photos.length <= 1;
      }
      function closeLightbox() {
        if (lightbox.hidden) return;
        const trigger = photos[current]?.trigger;
        lightbox.hidden = true;
        document.documentElement.classList.remove('homeward-lightbox-active');
        if (trigger?.isConnected) trigger.focus();
      }
      photoLinks.forEach((anchor, index) => {
        anchor.addEventListener('click', (event) => {
          if (!photos.length) return;
          event.preventDefault();
          showPhoto(index);
          lightbox.hidden = false;
          document.documentElement.classList.add('homeward-lightbox-active');
          const closeButton = lightbox.querySelector('[data-homeward-lightbox-close]');
          if (closeButton) closeButton.focus();
        });
      });
      lightboxClose?.addEventListener('click', closeLightbox);
      lightboxBackdrop?.addEventListener('click', closeLightbox);
      lightboxPrev?.addEventListener('click', () => showPhoto(current - 1));
      lightboxNext?.addEventListener('click', () => showPhoto(current + 1));
      document.addEventListener('keydown', (event) => {
        if (lightbox.hidden) return;
        if (event.key === 'Escape') {
          closeLightbox();
        } else if (event.key === 'ArrowLeft' && photos.length > 1) {
          event.preventDefault();
          showPhoto(current - 1);
        } else if (event.key === 'ArrowRight' && photos.length > 1) {
          event.preventDefault();
          showPhoto(current + 1);
        }
      });
    }

    const entry = root.querySelector('[data-homeward-clue-entry]');
    fetchJson(`${API}/widget?surface=page`)
      .then((settings) => {
        if (!settings.enabled || !settings.clueSubmissionEnabled) {
          entry.innerHTML = '<p>线索提交暂未开放。</p>';
          return;
        }
        entry.innerHTML = `<button class="homeward-button homeward-button--clue" type="button" aria-haspopup="dialog" data-homeward-clue="${escapeHtml(root.dataset.caseSlug)}" data-homeward-title="${escapeHtml(title)}">我有相关线索 ↗</button>`;
        mountClues(root, settings);
      })
      .catch((error) => {
        entry.textContent = '暂时无法确认线索提交服务：' + error.message;
      });
  });
})();
