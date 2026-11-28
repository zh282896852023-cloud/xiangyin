document.addEventListener("DOMContentLoaded", () => {
    // 顶部方向切换
    const tabCantonese = document.getElementById("tab-cantonese");
    const tabMandarin = document.getElementById("tab-mandarin");
    const panelCantonese = document.getElementById("panel-cantonese");
    const panelMandarin = document.getElementById("panel-mandarin");

    // 粤语 → 普通话
    const audioFile = document.getElementById("audio-file");
    const fileName = document.getElementById("file-name");
    const convertAudio = document.getElementById("convert-audio");
    const audioStatus = document.getElementById("audio-status");
    const recognizedText = document.getElementById("recognized-text");
    const translatedText = document.getElementById("translated-text");
    const resultAudio = document.getElementById("result-audio");
    const waveform = document.getElementById("waveform");

    // 普通话 → 粤语（语音）
    const mandarinAudioFile = document.getElementById("mandarin-audio-file");
    const mandarinFileName = document.getElementById("mandarin-file-name");
    const convertMandarinAudio = document.getElementById("convert-mandarin-audio");
    const mandarinAudioStatus = document.getElementById("mandarin-audio-status");
    const mandarinRecognizedText = document.getElementById("mandarin-recognized-text");
    const cantoneseTranslatedText = document.getElementById("cantonese-translated-text");
    const mandarinResultAudio = document.getElementById("mandarin-result-audio");
    const mandarinWaveform = document.getElementById("mandarin-waveform");

    // 普通话 → 粤语（文字，辅助入口）
    const mandarinInput = document.getElementById("mandarin-input");
    const convertText = document.getElementById("convert-text");
    const textStatus = document.getElementById("text-status");
    const cantoneseText = document.getElementById("cantonese-text");

    let audioPending = false;
    let mandarinAudioPending = false;
    let textPending = false;

    // 转换历史：仅保存在当前浏览器
    const historyKey = "meyeh-conversions-v1";
    const historyList = document.getElementById("history-list");
    const historyEmpty = document.getElementById("history-empty");
    const clearHistory = document.getElementById("clear-history");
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

    function bindWaveform(audio, wave) {
        audio.addEventListener("playing", () => wave.classList.add("playing"));
        for (const event of ["pause", "ended", "waiting", "emptied", "error"]) {
            audio.addEventListener(event, () => wave.classList.remove("playing"));
        }
    }

    bindWaveform(resultAudio, waveform);
    bindWaveform(mandarinResultAudio, mandarinWaveform);

    async function post(url, options) {
        const response = await fetch(url, { method: "POST", ...options });
        const data = await response.json().catch(() => null);
        if (!response.ok || !data?.ok) {
            throw new Error(data?.error || `转换失败（HTTP ${response.status}）`);
        }
        return data;
    }

    // 两个方向共用的上传逻辑：Content-Type 交给浏览器生成（自动带 boundary）
    function uploadPipeline(file, sourceLang, targetLang) {
        const form = new FormData();
        form.append("audio", file);
        form.append("source_lang", sourceLang);
        form.append("target_lang", targetLang);
        return post("/api/pipeline", { body: form });
    }

    // 共用的“上传 → 识别 → 转换 → 合成”流程，结果只写入传入的元素
    async function runPipeline(options) {
        const {
            file, sourceLang, targetLang, direction,
            status, recognized, translated, audio, pendingText, doneText,
        } = options;

        status.textContent = pendingText;
        recognized.textContent = "等待语音识别……";
        translated.textContent = "等待语言转换……";
        audio.pause();
        audio.removeAttribute("src");
        audio.load();

        try {
            const data = await uploadPipeline(file, sourceLang, targetLang);
            recognized.textContent = data.asr_text;
            translated.textContent = data.translated_text;
            audio.src = data.audio_url;
            audio.load();
            remember(direction, data.translated_text);
            status.textContent = doneText;
        } catch (error) {
            status.textContent = error.message;
        }
    }

    function showDirection(cantonese) {
        tabCantonese.classList.toggle("active", cantonese);
        tabMandarin.classList.toggle("active", !cantonese);
        tabCantonese.setAttribute("aria-pressed", String(cantonese));
        tabMandarin.setAttribute("aria-pressed", String(!cantonese));
        panelCantonese.hidden = !cantonese;
        panelMandarin.hidden = cantonese;
        // 切换方向时暂停两个播放器，避免串台
        resultAudio.pause();
        mandarinResultAudio.pause();
    }

    tabCantonese.addEventListener("click", () => showDirection(true));
    tabMandarin.addEventListener("click", () => showDirection(false));

    function checkAudioFile(input, nameEl, button) {
        const file = input.files[0];
        if (!file) {
            nameEl.textContent = "尚未选择文件";
            return null;
        }
        if (file.type && !file.type.startsWith("audio/")) {
            nameEl.textContent = "文件格式不正确，请选择音频文件";
            input.value = "";
            button.disabled = true;
            return null;
        }
        nameEl.textContent = "已选择：" + file.name;
        return file;
    }

    // 粤语录音 → 普通话
    audioFile.addEventListener("change", () => {
        const file = checkAudioFile(audioFile, fileName, convertAudio);
        convertAudio.disabled = audioPending || !file;
    });

    convertAudio.addEventListener("click", async () => {
        const file = audioFile.files[0];
        if (!file || audioPending) return;

        audioPending = true;
        audioFile.disabled = true;
        convertAudio.disabled = true;
        try {
            await runPipeline({
                file,
                sourceLang: "yue",
                targetLang: "zh",
                direction: "粤语 → 普通话",
                status: audioStatus,
                recognized: recognizedText,
                translated: translatedText,
                audio: resultAudio,
                pendingText: "正在识别、转换并合成语音……",
                doneText: "转换完成",
            });
        } finally {
            audioPending = false;
            audioFile.disabled = false;
            convertAudio.disabled = !audioFile.files.length;
        }
    });

    // 普通话录音 → 粤语
    mandarinAudioFile.addEventListener("change", () => {
        const file = checkAudioFile(mandarinAudioFile, mandarinFileName, convertMandarinAudio);
        convertMandarinAudio.disabled = mandarinAudioPending || !file;
    });

    convertMandarinAudio.addEventListener("click", async () => {
        const file = mandarinAudioFile.files[0];
        if (!file || mandarinAudioPending) return;

        mandarinAudioPending = true;
        mandarinAudioFile.disabled = true;
        convertMandarinAudio.disabled = true;
        try {
            await runPipeline({
                file,
                sourceLang: "zh",
                targetLang: "yue",
                direction: "普通话 → 粤语",
                status: mandarinAudioStatus,
                recognized: mandarinRecognizedText,
                translated: cantoneseTranslatedText,
                audio: mandarinResultAudio,
                pendingText: "正在识别普通话并合成粤语……",
                doneText: "转换完成",
            });
        } finally {
            mandarinAudioPending = false;
            mandarinAudioFile.disabled = false;
            convertMandarinAudio.disabled = !mandarinAudioFile.files.length;
        }
    });

    // 普通话文字 → 粤语文字（辅助入口，仍走 /api/translate）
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
