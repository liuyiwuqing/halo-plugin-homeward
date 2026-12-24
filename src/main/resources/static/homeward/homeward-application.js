(function () {
  const { API, fetchJson } = window.Homeward;
  const form = document.querySelector('[data-application-form]');
  if (!form) return;
  const availability = document.querySelector('[data-application-availability]');
  const success = document.querySelector('[data-application-success]');
  const successMessage = document.querySelector('[data-application-success-message]');
  const message = form.querySelector('[data-application-message]');
  const button = form.querySelector('[type=submit]');
  const submitLabel = form.querySelector('[data-application-submit-label]');
  const description = form.querySelector('[name="description"]');
  const charCount = form.querySelector('[data-application-char-count]');
  const aiButton = form.querySelector('[data-application-ai]');
  const aiLabel = form.querySelector('[data-application-ai-label]');
  let pending = false;
  let aiAllowed = false;
  let aiPending = false;

  function updateCounter() {
    if (charCount) charCount.textContent = `${description.value.length} / 4000`;
  }
  function syncAiButton() {
    if (!aiButton) return;
    aiButton.disabled = aiPending || description.value.trim().length < 10;
    aiButton.setAttribute('aria-busy', aiPending ? 'true' : 'false');
    if (aiLabel) aiLabel.textContent = aiPending ? '正在整理…' : 'AI 帮我整理';
  }
  description.addEventListener('input', () => {
    updateCounter();
    syncAiButton();
  });
  updateCounter();
  syncAiButton();

  fetchJson(`${API}/applications/config`)
    .then((config) => {
      availability.textContent = config.enabled ? '' : '寻亲申请暂未开放，请稍后再试。';
      form.hidden = !config.enabled;
      aiAllowed = Boolean(config.aiAssistEnabled);
      if (aiButton) aiButton.hidden = !aiAllowed;
      syncAiButton();
    })
    .catch((error) => {
      availability.textContent = error.message;
    });

  if (aiButton) {
    aiButton.addEventListener('click', async () => {
      if (!aiAllowed || aiPending) return;
      const content = description.value.trim();
      if (content.length < 10) {
        message.textContent = '请先填写至少 10 个字的详细情况，再使用 AI 整理。';
        message.dataset.state = 'error';
        return;
      }
      aiPending = true;
      message.textContent = '正在整理为书面说明…';
      message.dataset.state = '';
      syncAiButton();
      try {
        const body = {
          kind: 'application',
          personName: (form.elements.namedItem('personName').value || '').trim(),
          missingDate: (form.elements.namedItem('missingDate').value || '').trim(),
          missingLocation: (form.elements.namedItem('missingLocation').value || '').trim(),
          content,
        };
        const result = await fetchJson(`${API}/assist/organize`, {
          method: 'POST',
          body: JSON.stringify(body),
        });
        const text = typeof result?.text === 'string' ? result.text.trim() : '';
        if (!text) throw new Error('AI 未返回整理结果，请稍后重试。');
        description.value = text;
        updateCounter();
        message.textContent = '已整理为书面说明，可继续修改后提交。';
        message.dataset.state = 'success';
      } catch (error) {
        message.textContent = error.message;
        message.dataset.state = 'error';
      } finally {
        aiPending = false;
        syncAiButton();
      }
    });
  }

  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    if (pending || form.hidden || !form.reportValidity()) return;
    const values = Object.fromEntries(new FormData(form));
    values.consent = form.elements.namedItem('consent').checked;
    if (String(values.description || '').trim().length < 20) {
      message.textContent = '详细情况至少填写 20 字。';
      return;
    }
    pending = true;
    button.disabled = true;
    if (submitLabel) submitLabel.textContent = '正在提交…';
    message.textContent = '正在提交…';
    message.dataset.state = '';
    try {
      const result = await fetchJson(`${API}/applications`, {
        method: 'POST',
        body: JSON.stringify(values),
      });
      form.reset();
      form.hidden = true;
      availability.textContent = result.message;
      if (success) {
        success.hidden = false;
        if (successMessage) successMessage.textContent = result.message;
      }
      updateCounter();
      syncAiButton();
    } catch (error) {
      message.textContent = error.message;
      message.dataset.state = 'error';
    } finally {
      pending = false;
      button.disabled = false;
      if (submitLabel) submitLabel.textContent = '提交申请';
      updateCounter();
      syncAiButton();
    }
  });
})();
