const find = (id) => document.getElementById(id);
const history = find("history");
const messages = find("messages");
const prompt = find("prompt");
const submit = find("submit");
const fresh = find("new");
const status = find("status");
let conversationId = null;
let busy = false;

function setBusy(value) {
  busy = value;
  submit.disabled = value;
  fresh.disabled = value;
  prompt.readOnly = value;
  history.querySelectorAll("button").forEach((button) => { button.disabled = value; });
}

function showConversation(id) {
  conversationId = id;
  submit.textContent = id ? "发送追问" : "开始分析";
}

function addMessage(role, content) {
  const card = document.createElement("article");
  const name = document.createElement("strong");
  const text = document.createElement("pre");
  name.textContent = role === "assistant" ? "Grok" : "你";
  text.textContent = content;
  card.append(name, text);
  messages.append(card);
  return text;
}

async function getJson(url) {
  const response = await fetch(url);
  if (!response.ok) throw new Error("读取会话失败。");
  return response.json();
}

async function loadHistory() {
  const rows = await getJson("/api/conversations");
  history.replaceChildren(...rows.map(({ id, title }) => {
    const button = document.createElement("button");
    button.type = "button";
    button.textContent = title;
    button.disabled = busy;
    if (id === conversationId) button.setAttribute("aria-current", "true");
    button.addEventListener("click", async () => {
      setBusy(true);
      status.textContent = "";
      try {
        const list = await getJson("/api/conversations/" + id);
        showConversation(id);
        for (const entry of history.children) entry.removeAttribute("aria-current");
        button.setAttribute("aria-current", "true");
        messages.replaceChildren();
        for (const item of list) addMessage(item.role, item.content);
        prompt.value = "";
      } catch (error) {
        status.textContent = error.message;
      } finally {
        setBusy(false);
      }
    });
    return button;
  }));
}

async function readAnalysis(response, answer) {
  if (!response.ok || !response.body) throw new Error("分析请求失败（HTTP " + response.status + "）。");
  const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
  let buffered = "";
  try {
    for (;;) {
      const { value, done } = await reader.read();
      if (done) throw new Error("连接提前结束。");
      buffered += value;
      let boundary;
      while ((boundary = buffered.indexOf("\n\n")) >= 0) {
        const [event, data] = buffered.slice(0, boundary).split("\n");
        buffered = buffered.slice(boundary + 2);
        if (!data?.startsWith("data: ")) continue;
        const payload = JSON.parse(data.slice(6));
        if (event === "event: delta") answer.append(payload);
        if (event === "event: done") return payload;
        if (event === "event: problem") throw new Error(payload);
      }
    }
  } finally {
    await reader.cancel().catch(() => {});
    reader.releaseLock();
  }
}

fresh.addEventListener("click", () => {
  showConversation(null);
  messages.replaceChildren();
  for (const entry of history.children) entry.removeAttribute("aria-current");
  prompt.value = "";
  status.textContent = "";
  prompt.focus();
});

find("analysis").addEventListener("submit", async (event) => {
  event.preventDefault();
  const text = prompt.value.trim();
  if (busy || !text) return;
  setBusy(true);
  status.textContent = "正在等待 Grok 回复…";
  const question = addMessage("user", text);
  const answer = addMessage("assistant", "");
  try {
    const response = await fetch("/api/analysis", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ conversationId, text }),
    });
    showConversation(await readAnalysis(response, answer));
    prompt.value = "";
    status.textContent = "已保存。";
    await loadHistory().catch(() => { status.textContent = "已保存，历史列表暂时无法刷新。"; });
  } catch (error) {
    if (!answer.textContent) {
      question.closest("article").remove();
      answer.closest("article").remove();
    }
    status.textContent = error.message;
  } finally {
    setBusy(false);
  }
});

loadHistory().catch((error) => { status.textContent = error.message; });

