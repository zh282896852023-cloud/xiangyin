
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

    async function post(url, options) {
        const response = await fetch(url, { method: "POST", ...options });
        const data = await response.json().catch(() => null);
        if (!response.ok || !data?.ok) {
            throw new Error(data?.error || `转换失败（HTTP ${response.status}）`);
        }
        return data;
    }

    // 切换粤语转普通话
    tabCantonese.addEventListener("click", () => {
        tabCantonese.classList.add("active");
        tabMandarin.classList.remove("active");

        panelCantonese.hidden = false;
        panelMandarin.hidden = true;
    });

    // 切换普通话转粤语
    tabMandarin.addEventListener("click", () => {
        tabMandarin.classList.add("active");
        tabCantonese.classList.remove("active");

        panelMandarin.hidden = false;
        panelCantonese.hidden = true;
    });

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
