
document.addEventListener("DOMContentLoaded", () => {
    // 获取页面元素
    const tabCantonese = document.getElementById("tab-cantonese");
    const tabMandarin = document.getElementById("tab-mandarin");

    const panelCantonese = document.getElementById("panel-cantonese");
    const panelMandarin = document.getElementById("panel-mandarin");

    const audioFile = document.getElementById("audio-file");
    const fileName = document.getElementById("file-name");
    const convertAudio = document.getElementById("convert-audio");
    const audioStatus = document.getElementById("audio-status");
    const recognizedText = document.getElementById("recognized-text");
    const translatedText = document.getElementById("translated-text");
    const resultAudio = document.getElementById("result-audio");
    const mandarinInput = document.getElementById("mandarin-input");
    const convertText = document.getElementById("convert-text");
    const textStatus = document.getElementById("text-status");
    const cantoneseText = document.getElementById("cantonese-text");
    let audioPending = false;
    let textPending = false;

    const historyKey = "meyeh-conversions-v1";
    const historyList = document.getElementById("history-list");
    const historyEmpty = document.getElementById("history-empty");
    const clearHistory = document.getElementById("clear-history");
    const waveform = document.getElementById("waveform");
    let history = [];
    try {
        const saved = JSON.parse(localStorage.getItem(historyKey));
        if (Array.isArray(saved)) {
            history = saved.filter((item) => item &&
                typeof item.direction === "string" &&
                typeof item.result === "string").slice(0, 10);
        }
    } catch {
        // 转换仍可使用，历史仅在当前页面有效。
    }

    function renderHistory() {
        historyList.replaceChildren();
        for (const item of history) {
            const row = document.createElement("li");
            const heading = document.createElement("strong");
            const result = document.createElement("p");
            heading.textContent = item.direction;
            result.textContent = item.result;
            row.append(heading, result);
            historyList.append(row);
        }
        historyEmpty.hidden = history.length > 0;
        clearHistory.hidden = history.length === 0;
    }

    function saveHistory() {
        try {
            localStorage.setItem(historyKey, JSON.stringify(history));
        } catch {
            // 保留当前页面内的历史。
        }
        renderHistory();
    }

    function remember(direction, result) {
        history = [{ direction, result }, ...history].slice(0, 10);
        saveHistory();
    }

    clearHistory.addEventListener("click", () => {
        if (!window.confirm("清除此浏览器中的转换历史？")) return;
        history = [];
        saveHistory();
        document.getElementById("history").focus();
    });
    renderHistory();

    resultAudio.addEventListener("playing", () => waveform.classList.add("playing"));
    for (const event of ["pause", "ended", "waiting", "emptied", "error"]) {
        resultAudio.addEventListener(event, () => waveform.classList.remove("playing"));
    }

    async function post(url, options) {
        const response = await fetch(url, { method: "POST", ...options });
        const data = await response.json().catch(() => null);
        if (!response.ok || !data?.ok) {
            throw new Error(data?.error || `转换失败（HTTP ${response.status}）`);
        }
        return data;
    }

    function showDirection(cantonese) {
        tabCantonese.classList.toggle("active", cantonese);
        tabMandarin.classList.toggle("active", !cantonese);
        tabCantonese.setAttribute("aria-pressed", String(cantonese));
        tabMandarin.setAttribute("aria-pressed", String(!cantonese));
        panelCantonese.hidden = !cantonese;
        panelMandarin.hidden = cantonese;
        if (!cantonese) resultAudio.pause();
    }

    tabCantonese.addEventListener("click", () => showDirection(true));
    tabMandarin.addEventListener("click", () => showDirection(false));

    // 选择音频文件
    audioFile.addEventListener("change", () => {
        const file = audioFile.files[0];

        convertAudio.disabled = audioPending || !file;
        if (!file) {
            fileName.textContent = "尚未选择文件";
            return;
        }

        // 检查是否为音频文件
        if (file.type && !file.type.startsWith("audio/")) {
            fileName.textContent = "文件格式不正确，请选择音频文件";
            audioFile.value = "";
            convertAudio.disabled = true;
            return;
        }

        // 显示文件名称
        fileName.textContent = "已选择：" + file.name;
    });

    convertAudio.addEventListener("click", async () => {
        const file = audioFile.files[0];
        if (!file || audioPending) return;

        const form = new FormData();
        form.append("audio", file);
        form.append("source_lang", "yue");
        form.append("target_lang", "zh");
        audioPending = true;
        audioFile.disabled = true;
        convertAudio.disabled = true;
        audioStatus.textContent = "正在识别、转换并合成语音……";
        recognizedText.textContent = "等待语音识别……";
        translatedText.textContent = "等待语言转换……";
        resultAudio.removeAttribute("src");
        resultAudio.load();
        try {
            const data = await post("/api/pipeline", { body: form });
            recognizedText.textContent = data.asr_text;
            translatedText.textContent = data.translated_text;
            resultAudio.src = data.audio_url;
            remember("粤语 → 普通话", data.translated_text);
            audioStatus.textContent = "转换完成";
        } catch (error) {
            audioStatus.textContent = error.message;
        } finally {
            audioPending = false;
            audioFile.disabled = false;
            convertAudio.disabled = !audioFile.files.length;
        }
    });

    mandarinInput.addEventListener("input", () => {
        convertText.disabled = textPending || !mandarinInput.value.trim();
    });

    convertText.addEventListener("click", async () => {
        const text = mandarinInput.value.trim();
        if (!text || textPending) return;

        textPending = true;
        mandarinInput.disabled = true;
        convertText.disabled = true;
        textStatus.textContent = "正在转换文字……";
        cantoneseText.textContent = "等待语言转换……";
        try {
            const data = await post("/api/translate", {
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ text, source_lang: "zh", target_lang: "yue" }),
            });
            cantoneseText.textContent = data.text;
            remember("普通话 → 粤语", data.text);
            textStatus.textContent = "转换完成";
        } catch (error) {
            textStatus.textContent = error.message;
        } finally {
            textPending = false;
            mandarinInput.disabled = false;
            convertText.disabled = !mandarinInput.value.trim();
        }
    });
});
