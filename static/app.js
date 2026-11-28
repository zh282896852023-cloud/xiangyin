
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
    const audioFileMandarin = document.getElementById("audio-file-mandarin");
    const fileNameMandarin = document.getElementById("file-name-mandarin");
    const convertAudioMandarin = document.getElementById("convert-audio-mandarin");
    const audioStatusMandarin = document.getElementById("audio-status-mandarin");
    const recognizedTextMandarin = document.getElementById("recognized-text-mandarin");
    const translatedTextMandarin = document.getElementById("translated-text-mandarin");
    const resultAudioMandarin = document.getElementById("result-audio-mandarin");
    const waveformMandarin = document.getElementById("waveform-mandarin");
    const showBigCantonese = document.getElementById("show-big-cantonese");
    const showBigMandarin = document.getElementById("show-big-mandarin");
    let audioPending = false;
    let audioPendingMandarin = false;

    // 四个视图切换
    const navItems = Array.from(document.querySelectorAll(".nav-item"));
    const views = {
        chat: document.getElementById("view-chat"),
        phrases: document.getElementById("view-phrases"),
        history: document.getElementById("view-history"),
        settings: document.getElementById("view-settings"),
    };

    function showView(name) {
        closeFeature();
        for (const [key, view] of Object.entries(views)) {
            const isActive = key === name;
            view.hidden = !isActive;
            view.classList.toggle("active", isActive);
        }
        for (const item of navItems) {
            const isActive = item.dataset.view === name;
            item.classList.toggle("active", isActive);
            if (isActive) item.setAttribute("aria-current", "page");
            else item.removeAttribute("aria-current");
        }
        window.scrollTo(0, 0);
    }

    for (const item of navItems) {
        item.addEventListener("click", () => showView(item.dataset.view));
    }

    // 大字卡与详情弹层
    const bigCard = document.getElementById("big-card");
    const bigCardBody = document.getElementById("big-card-body");
    const bigCardBack = document.getElementById("big-card-back");
    const detailCard = document.getElementById("detail-card");
    const detailBody = document.getElementById("detail-body");
    const detailBack = document.getElementById("detail-back");
    let overlayReturnFocus = null;
    let overlayScrollY = 0;

    function showOverlay(overlay, focusTarget) {
        overlayScrollY = window.scrollY;
        overlayReturnFocus = document.activeElement;
        overlay.hidden = false;
        document.body.classList.add("big-card-open");
        if (focusTarget) focusTarget.focus();
    }

    function hideOverlay(overlay) {
        if (overlay.hidden) return;
        overlay.hidden = true;
        document.body.classList.remove("big-card-open");
        window.scrollTo(0, overlayScrollY);
        if (overlayReturnFocus && typeof overlayReturnFocus.focus === "function") {
            overlayReturnFocus.focus({ preventScroll: true });
        }
        overlayReturnFocus = null;
    }

    function openBigCard(entries) {
        bigCardBody.replaceChildren();
        let shown = 0;
        for (const entry of entries) {
            if (!entry.text) continue;
            const block = document.createElement("div");
            block.className = "big-card-block";
            const label = document.createElement("span");
            label.className = "big-card-lang";
            label.textContent = entry.label;
            const text = document.createElement("p");
            text.className = "big-card-text";
            text.textContent = entry.text;
            block.append(label, text);
            bigCardBody.append(block);
            shown += 1;
        }
        if (!shown) return;
        showOverlay(bigCard, bigCardBack);
    }

    bigCardBack.addEventListener("click", () => hideOverlay(bigCard));
    detailBack.addEventListener("click", () => hideOverlay(detailCard));
    for (const overlay of [bigCard, detailCard]) {
        overlay.addEventListener("click", (event) => {
            if (event.target === overlay) hideOverlay(overlay);
        });
    }
    document.addEventListener("keydown", (event) => {
        if (event.key !== "Escape") return;
        if (!detailCard.hidden) hideOverlay(detailCard);
        else hideOverlay(bigCard);
    });

    for (const card of document.querySelectorAll(".phrase-card")) {
        card.addEventListener("click", () => {
            openBigCard([
                { label: "普通话", text: card.dataset.zh },
                { label: "粤语", text: card.dataset.yue },
            ]);
        });
    }

    // 常用语朗读：按需合成并缓存，同一时间只播一段
    const voiceCache = new Map();
    const voiceAudio = new Audio();
    let voicePlayingButton = null;

    function resetVoiceButton(button) {
        if (!button) return;
        button.disabled = false;
        button.textContent = button.dataset.lang === "yue" ? "听粤语" : "听普通话";
    }

    function voiceMessageFor(button) {
        const box = button.closest(".phrase-voice");
        return box ? box.querySelector(".voice-message") : null;
    }

    function showVoiceError(button, message) {
        const box = voiceMessageFor(button);
        if (!box) return;
        box.textContent = message;
        box.hidden = false;
    }

    function clearVoiceError(button) {
        const box = voiceMessageFor(button);
        if (!box) return;
        box.textContent = "";
        box.hidden = true;
    }

    voiceAudio.addEventListener("ended", () => {
        resetVoiceButton(voicePlayingButton);
        voicePlayingButton = null;
    });

    for (const button of document.querySelectorAll(".voice-button")) {
        button.addEventListener("click", async () => {
            const lang = button.dataset.lang;
            const text = button.dataset.text;
            if (!lang || !text) return;

            voiceAudio.pause();
            resetVoiceButton(voicePlayingButton);
            voicePlayingButton = null;
            clearVoiceError(button);

            const key = `${lang}|${text}`;
            try {
                let url = voiceCache.get(key);
                if (!url) {
                    button.disabled = true;
                    button.textContent = "合成中…";
                    const data = await post("/api/tts", {
                        headers: { "Content-Type": "application/json" },
                        body: JSON.stringify({ text, language: lang }),
                    });
                    url = data.audio_url;
                    voiceCache.set(key, url);
                }

                voiceAudio.src = url;
                voicePlayingButton = button;
                button.textContent = "朗读中…";
                const playing = voiceAudio.play();
                if (playing) {
                    playing.catch(() => {
                        showVoiceError(button, "音频播放失败，请重试");
                        resetVoiceButton(button);
                        if (voicePlayingButton === button) voicePlayingButton = null;
                    });
                }
            } catch (error) {
                showVoiceError(button, error.message || "语音合成失败，请重试");
                resetVoiceButton(button);
                if (voicePlayingButton === button) voicePlayingButton = null;
            }
        });
    }

    showBigCantonese.addEventListener("click", () => {
        openBigCard([
            { label: "普通话", text: translatedText.textContent },
            { label: "粤语", text: recognizedText.textContent },
        ]);
    });

    showBigMandarin.addEventListener("click", () => {
        openBigCard([
            { label: "粤语", text: translatedTextMandarin.textContent },
            { label: "普通话", text: recognizedTextMandarin.textContent },
        ]);
    });

    const historyKey = "meyeh-conversions-v1";
    const historyList = document.getElementById("history-list");
    const historyEmpty = document.getElementById("history-empty");
    const clearHistory = document.getElementById("clear-history");
    const historySection = document.getElementById("history");
    const waveform = document.getElementById("waveform");
    let history = [];
    try {
        const saved = JSON.parse(localStorage.getItem(historyKey));
        if (Array.isArray(saved)) {
            history = saved
                .filter((item) => item &&
                    typeof item.direction === "string" &&
                    typeof item.result === "string")
                .slice(0, 10)
                .map((item) => ({
                    direction: item.direction,
                    result: item.result,
                    source: typeof item.source === "string" ? item.source : "",
                    time: typeof item.time === "string" ? item.time : "",
                    audio_url: typeof item.audio_url === "string" ? item.audio_url : "",
                    favorite: Boolean(item.favorite),
                }));
        }
    } catch {
        // 转换仍可使用，历史仅在当前页面有效。
    }

    function targetLabel(direction) {
        const parts = String(direction || "").split("→");
        const target = parts.length > 1 ? parts[parts.length - 1].trim() : "";
        return target || "译文";
    }

    function formatTime(value) {
        if (!value) return "时间未记录";
        const date = new Date(value);
        if (Number.isNaN(date.getTime())) return String(value);
        const pad = (number) => String(number).padStart(2, "0");
        return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
    }

    function createActionButton(action, label, index) {
        const button = document.createElement("button");
        button.type = "button";
        button.dataset.action = action;
        button.dataset.index = String(index);
        button.textContent = label;
        return button;
    }

    function dateGroupLabel(value) {
        const date = new Date(value);
        if (Number.isNaN(date.getTime())) return "较早";
        const today = new Date();
        const startToday = new Date(today.getFullYear(), today.getMonth(), today.getDate());
        const startDate = new Date(date.getFullYear(), date.getMonth(), date.getDate());
        const days = Math.round((startToday - startDate) / 86400000);
        if (days === 0) return "今天";
        if (days === 1) return "昨天";
        return `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,"0")}-${String(date.getDate()).padStart(2,"0")}`;
    }

    function renderHistory() {
        historyList.replaceChildren();
        let previousGroup = "";
        history.forEach((item, index) => {
            const group = dateGroupLabel(item.time);
            if (group !== previousGroup) {
                const dateHeading = document.createElement("li");
                dateHeading.className = "history-date";
                dateHeading.textContent = group;
                historyList.append(dateHeading);
                previousGroup = group;
            }
            const row = document.createElement("li");
            row.className = "history-item";

            const head = document.createElement("div");
            head.className = "history-head";
            const heading = document.createElement("strong");
            heading.textContent = item.direction;
            const time = document.createElement("time");
            time.textContent = formatTime(item.time);
            if (item.time) time.dateTime = item.time;
            head.append(heading, time);

            const result = document.createElement("p");
            result.className = "history-result";
            result.textContent = item.result;
            const source = document.createElement("p");
            source.className = "history-source";
            source.textContent = item.source ? `原话：${item.source}` : "原话未记录";

            const actions = document.createElement("div");
            actions.className = "history-actions";
            const deleteButton = createActionButton("delete", "删除", index);
            deleteButton.classList.add("danger");
            actions.append(
                createActionButton("detail", "查看详情", index),
                createActionButton("zoom", "放大译文", index),
                createActionButton("favorite", item.favorite ? "取消收藏" : "收藏", index),
                createActionButton("replay", item.audio_url ? "重播" : "无音频", index),
                deleteButton
            );

            row.append(head, source, result, actions);
            historyList.append(row);
        });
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

    function remember(direction, result, source, audioUrl = "") {
        history = [{
            direction,
            result,
            source: typeof source === "string" ? source : "",
            time: new Date().toISOString(),
            audio_url: typeof audioUrl === "string" ? audioUrl : "",
            favorite: false,
        }, ...history].slice(0, 10);
        saveHistory();
    }

    function openDetail(index) {
        const item = history[index];
        if (!item) return;
        detailBody.replaceChildren();
        const rows = [
            ["方向", item.direction],
            ["时间", formatTime(item.time)],
            ["原话", item.source || "原话未记录"],
            ["译文", item.result],
        ];
        for (const [label, value] of rows) {
            const term = document.createElement("dt");
            term.textContent = label;
            const description = document.createElement("dd");
            description.textContent = value || "未记录";
            detailBody.append(term, description);
        }
        showOverlay(detailCard, detailBack);
    }

    function deleteHistory(index) {
        history.splice(index, 1);
        saveHistory();
        const buttons = historyList.querySelectorAll('[data-action="detail"]');
        const target = buttons[Math.min(index, buttons.length - 1)];
        if (target) target.focus();
        else historySection.focus();
    }

    historyList.addEventListener("click", (event) => {
        const button = event.target.closest("button[data-action]");
        if (!button) return;
        const index = Number(button.dataset.index);
        const item = history[index];
        if (!item) return;
        const action = button.dataset.action;
        if (action === "detail") openDetail(index);
        else if (action === "zoom") openBigCard([{ label: targetLabel(item.direction), text: item.result }]);
        else if (action === "favorite") {
            item.favorite = !item.favorite;
            saveHistory();
        } else if (action === "replay") {
            if (item.audio_url) playUrl(item.audio_url, button);
        } else if (action === "delete") deleteHistory(index);
    });

    clearHistory.addEventListener("click", () => {
        if (!window.confirm("清除此浏览器中的转换历史？")) return;
        history = [];
        saveHistory();
        historySection.focus();
    });
    renderHistory();

    resultAudio.addEventListener("playing", () => waveform.classList.add("playing"));
    for (const event of ["pause", "ended", "waiting", "emptied", "error"]) {
        resultAudio.addEventListener(event, () => waveform.classList.remove("playing"));
    }
    for (const event of ["pause", "ended", "emptied"]) {
        resultAudio.addEventListener(event, () => { resultAudio.playbackRate = 1; });
        resultAudioMandarin.addEventListener(event, () => { resultAudioMandarin.playbackRate = 1; });
    }

    resultAudioMandarin.addEventListener("playing", () => waveformMandarin.classList.add("playing"));
    for (const event of ["pause", "ended", "waiting", "emptied", "error"]) {
        resultAudioMandarin.addEventListener(event, () => waveformMandarin.classList.remove("playing"));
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
        if (!cantonese) { resultAudio.pause(); resultAudio.playbackRate = 1; }
        if (cantonese) { resultAudioMandarin.pause(); resultAudioMandarin.playbackRate = 1; }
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
prepareMemo("cantonese", data.asr_text);
            translatedText.textContent = data.translated_text;
            resultAudio.src = data.audio_url;
            remember("粤语 → 普通话", data.translated_text, data.asr_text, data.audio_url);
            showBigCantonese.disabled = false;
            audioStatus.textContent = "转换完成";
        } catch (error) {
            audioStatus.textContent = error.message;
        } finally {
            audioPending = false;
            audioFile.disabled = false;
            convertAudio.disabled = !audioFile.files.length;
        }
    });

    // 选择普通话音频文件
    audioFileMandarin.addEventListener("change", () => {
        const file = audioFileMandarin.files[0];

        convertAudioMandarin.disabled = audioPendingMandarin || !file;
        if (!file) {
            fileNameMandarin.textContent = "尚未选择文件";
            return;
        }

        if (file.type && !file.type.startsWith("audio/")) {
            fileNameMandarin.textContent = "文件格式不正确，请选择音频文件";
            audioFileMandarin.value = "";
            convertAudioMandarin.disabled = true;
            return;
        }

        fileNameMandarin.textContent = "已选择：" + file.name;
    });

    convertAudioMandarin.addEventListener("click", async () => {
        const file = audioFileMandarin.files[0];
        if (!file || audioPendingMandarin) return;

        const form = new FormData();
        form.append("audio", file);
        form.append("source_lang", "zh");
        form.append("target_lang", "yue");
        audioPendingMandarin = true;
        audioFileMandarin.disabled = true;
        convertAudioMandarin.disabled = true;
        audioStatusMandarin.textContent = "正在识别、转换并合成语音……";
        recognizedTextMandarin.textContent = "等待语音识别……";
        translatedTextMandarin.textContent = "等待语言转换……";
        resultAudioMandarin.removeAttribute("src");
        resultAudioMandarin.load();
        try {
            const data = await post("/api/pipeline", { body: form });
            recognizedTextMandarin.textContent = data.asr_text;
prepareMemo("mandarin", data.asr_text);
            translatedTextMandarin.textContent = data.translated_text;
            resultAudioMandarin.src = data.audio_url;
            remember("普通话 → 粤语", data.translated_text, data.asr_text, data.audio_url);
            showBigMandarin.disabled = false;
            audioStatusMandarin.textContent = "转换完成";
        } catch (error) {
            audioStatusMandarin.textContent = error.message;
        } finally {
            audioPendingMandarin = false;
            audioFileMandarin.disabled = false;
            convertAudioMandarin.disabled = !audioFileMandarin.files.length;
        }
    });

    // 设置：字号
    const fontKey = "meyeh-font-size";
    const fontSizes = ["standard", "large", "xlarge"];
    const fontRadios = Array.from(document.querySelectorAll('input[name="font-size"]'));

    function applyFontSize(value) {
        const size = fontSizes.includes(value) ? value : "standard";
        document.documentElement.dataset.fontSize = size;
        for (const radio of fontRadios) radio.checked = radio.value === size;
    }

    let savedFontSize = "standard";
    try {
        savedFontSize = localStorage.getItem(fontKey) || "standard";
    } catch {
        // 使用默认字号。
    }
    applyFontSize(savedFontSize);

    for (const radio of fontRadios) {
        radio.addEventListener("change", () => {
            if (!radio.checked) return;
            applyFontSize(radio.value);
            try {
                localStorage.setItem(fontKey, radio.value);
            } catch {
                // 字号仍在当前页面生效。
            }
        });
    }

    // 对话辅助与本机记录
    function makeButton(label, action) {
        const button = document.createElement("button");
        button.type = "button";
        button.className = "big-card-button";
        button.textContent = label;
        button.addEventListener("click", action);
        return button;
    }

    const labels = { zh: "普通话", yue: "粤语" };
    let todoList = null;
    const placeholders = ["等待语言转换……", "等待语音识别……"];

    for (const [source, target, original, trigger, cardButton, audio, translated] of [
        ["yue", "zh", recognizedText, convertAudio, showBigCantonese, resultAudio, translatedText],
        ["zh", "yue", recognizedTextMandarin, convertAudioMandarin, showBigMandarin, resultAudioMandarin, translatedTextMandarin],
    ]) {
        const editor = document.createElement("form");
        editor.className = "phrase-group";
        editor.hidden = true;
        editor.innerHTML = `<label>修改识别原话<textarea required maxlength="2000"></textarea></label>
            <button class="big-card-button" type="submit">重新翻译</button>
            <p role="status"></p>`;
        const input = editor.querySelector("textarea");
        const submit = editor.querySelector("button");
        const status = editor.querySelector("p");
        let requestVersion = 0;
        const toggle = makeButton("修改原话", () => {
            editor.hidden = !editor.hidden;
            if (!editor.hidden) {
                input.value = original.textContent;
                input.focus();
            }
        });
        const actions = document.createElement("div");
        actions.className = "result-actions";
        actions.hidden = true;
        const slowButton = makeButton("慢速重听", () => {
            if (!audio.getAttribute("src")) return;
            audio.playbackRate = 0.7;
            audio.preservesPitch = true;
            audio.webkitPreservesPitch = true;
            audio.currentTime = 0;
            const playing = audio.play();
            if (playing) playing.catch(() => { audio.playbackRate = 1; });
        });
        let todoTimer = 0;
        const todoButton = makeButton("加到待办", () => {
            const text = translated.textContent.trim();
            const message = !text || placeholders.includes(text)
                ? "没有可加入的内容"
                : todoList ? todoList.add(text) : "待办不可用";
            todoButton.textContent = message;
            clearTimeout(todoTimer);
            todoTimer = setTimeout(() => { todoButton.textContent = "加到待办"; }, 1500);
        });
        actions.append(slowButton, todoButton);
        cardButton.after(toggle, actions, editor);
        const sync = () => {
            toggle.disabled = cardButton.disabled;
            actions.hidden = cardButton.disabled;
        };
        sync();
        new MutationObserver(sync).observe(cardButton, { attributes: true, attributeFilter: ["disabled"] });
        trigger.addEventListener("click", () => {
            requestVersion += 1;
            editor.hidden = true;
            status.textContent = "";
            actions.hidden = true;
            audio.playbackRate = 1;
        });
        editor.addEventListener("submit", async (event) => {
            event.preventDefault();
            const text = input.value.trim();
            if (!text || submit.disabled) return;
            const version = requestVersion;
            submit.disabled = true;
            status.textContent = "正在重新翻译……";
            try {
                const data = await post("/api/translate", {
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify({ text, source_lang: source, target_lang: target }),
                });
                if (version !== requestVersion) return;
                status.textContent = "已生成新译文";
                remember(labels[source] + " → " + labels[target], data.text, text);
                openBigCard([{ label: labels[target], text: data.text }]);
            } catch (error) {
                if (version === requestVersion) status.textContent = error.message;
            } finally {
                submit.disabled = false;
            }
        });
    }

    function addLocalList(parent, title, fields, checklist) {
        const key = checklist ? "meyeh-checklist" : "meyeh-custom-phrases";
        const section = document.createElement("section");
        section.className = "workspace phrase-group";
        const heading = document.createElement("h2");
        heading.textContent = title;
        const form = document.createElement("form");
        const inputs = fields.map((field) => {
            const label = document.createElement("label");
            label.textContent = field;
            const input = document.createElement("input");
            input.required = true;
            input.maxLength = 120;
            label.append(input);
            form.append(label);
            return input;
        });
        const submit = document.createElement("button");
        submit.type = "submit";
        submit.className = "big-card-button";
        submit.textContent = "添加";
        form.append(submit);
        const status = document.createElement("p");
        status.setAttribute("role", "status");
        const list = document.createElement("ul");
        let items = [];
        let editing = null;
        try {
            const saved = JSON.parse(localStorage.getItem(key));
            if (Array.isArray(saved)) items = saved.filter((item) =>
                item?.values?.length === fields.length && Array.isArray(item.values) &&
                item.values.every((value) => typeof value === "string")).slice(0, 50);
        } catch {
            status.textContent = "无法读取本机记录。";
        }

        function save() {
            try {
                localStorage.setItem(key, JSON.stringify(items));
                status.textContent = "";
            } catch {
                status.textContent = "无法保存到本机，本次打开期间仍可使用。";
            }
        }

        function render() {
            list.replaceChildren();
            for (const item of items) {
                const row = document.createElement("li");
                if (checklist) {
                    const label = document.createElement("label");
                    const checkbox = document.createElement("input");
                    checkbox.type = "checkbox";
                    checkbox.checked = Boolean(item.done);
                    checkbox.addEventListener("change", () => {
                        item.done = checkbox.checked;
                        save();
                    });
                    label.append(checkbox, item.values[0]);
                    row.append(label);
                } else {
                    row.append(makeButton(item.values[0], () => openBigCard(
                        item.values.map((text, index) => ({ label: fields[index], text })),
                    )));
                    row.append(makeButton("编辑", () => {
                        editing = item;
                        inputs.forEach((input, index) => { input.value = item.values[index]; });
                        submit.textContent = "保存修改";
                        inputs[0].focus();
                    }));
                }
                row.append(makeButton("删除", () => {
                    items = items.filter((entry) => entry !== item);
                    if (editing === item) resetForm();
                    save();
                    render();
                    inputs[0].focus();
                }));
                list.append(row);
            }
            share.hidden = !checklist || !items.length;
        }

        function resetForm() {
            editing = null;
            form.reset();
            submit.textContent = "添加";
        }

        const share = makeButton("预览待办图片", () => openBigCard(items.map((item) => ({
            label: item.done ? "已完成" : "待完成", text: item.values[0],
        }))));
        form.addEventListener("submit", (event) => {
            event.preventDefault();
            const values = inputs.map((input) => input.value.trim());
            if (values.some((value) => !value)) return;
            if (editing) editing.values = values;
            else if (items.length < 50) items.push({ values, done: false });
            else {
                status.textContent = "最多保存 50 条，请先删除一条。";
                return;
            }
            resetForm();
            save();
            render();
        });
        section.append(heading, form, status, list);
        if (checklist) section.append(share);
        parent.append(section);
        render();
        if (!checklist) return null;
        return {
            add(text) {
                const value = String(text || "").trim();
                if (!value) return "没有可加入的内容";
                if (items.some((item) => item.values && item.values[0] === value)) return "已在待办里";
                if (items.length >= 50) return "待办已满";
                items.push({ values: [value], done: false });
                save();
                render();
                return "已加入待办";
            },
        };
    }

    addLocalList(views.phrases, "我的短语", ["普通话", "粤语"], false);
    todoList = addLocalList(views.settings, "办事待办", ["待办事项"], true);

    const saveImage = makeButton("保存为图片", () => {
        const canvas = document.createElement("canvas");
        const context = canvas.getContext("2d");
        if (!context) return;
        const width = 900;
        const font = '32px "Microsoft YaHei", sans-serif';
        context.font = font;
        const lines = [];
        for (const block of bigCardBody.querySelectorAll(".big-card-block")) {
            lines.push(block.querySelector(".big-card-lang").textContent);
            for (const paragraph of block.querySelector(".big-card-text").textContent.split("\n")) {
                let line = "";
                for (const character of paragraph) {
                    if (context.measureText(line + character).width > width - 100) {
                        lines.push(line);
                        line = "";
                    }
                    line += character;
                }
                lines.push(line);
            }
            lines.push("");
        }
        canvas.width = width;
        canvas.height = 120 + lines.length * 46;
        context.fillStyle = "#fffcf5";
        context.fillRect(0, 0, canvas.width, canvas.height);
        context.fillStyle = "#225a4c";
        context.font = font;
        context.fillText("咩都通", 50, 62);
        lines.forEach((line, index) => context.fillText(line, 50, 116 + index * 46));
        canvas.toBlob((blob) => {
            if (!blob) return;
            const url = URL.createObjectURL(blob);
            const link = document.createElement("a");
            link.href = url;
            link.download = "咩都通.png";
            document.body.append(link);
            link.click();
            link.remove();
            window.setTimeout(() => URL.revokeObjectURL(url), 30000);
        });
    });
    bigCardBody.after(saveImage);

    // 双模式共用播放、设置和离线能力
    const dualAudio = new Audio();
    const dualCache = new Map();
    const speechRate = document.getElementById("speech-rate");
    const highContrast = document.getElementById("high-contrast");
    let currentRate = 1;

    function applyPlaybackRate() {
        for (const audio of [dualAudio, voiceAudio, resultAudio, resultAudioMandarin]) {
            audio.playbackRate = currentRate;
            audio.preservesPitch = true;
        }
    }

    function stopDualPlayback() {
        dualAudio.pause();
        voiceAudio.pause();
        resultAudio.pause();
        resultAudioMandarin.pause();
        resetVoiceButton(voicePlayingButton);
        voicePlayingButton = null;
    }

    async function playUrl(url, button, statusElement) {
        if (!url) return false;
        stopDualPlayback();
        const idleLabel = button ? (button.dataset.idleLabel || button.textContent) : "";
        if (button) {
            button.dataset.idleLabel = idleLabel;
            button.textContent = "播放中…";
        }
        dualAudio.src = url;
        applyPlaybackRate();
        try {
            await dualAudio.play();
            if (statusElement) statusElement.textContent = "正在播放";
            return true;
        } catch {
            if (statusElement) statusElement.textContent = "浏览器限制自动播放，请再点一次播放按钮。";
            if (button) button.textContent = "点这里播放";
            return false;
        } finally {
            if (button && dualAudio.paused) button.textContent = idleLabel;
        }
    }
    dualAudio.addEventListener("ended", () => {
        document.querySelectorAll("[data-idle-label]").forEach((button) => {
            button.textContent = button.dataset.idleLabel;
        });
    });

    async function speakText(text, language, button, statusElement) {
        const content = String(text || "").trim();
        if (!content) return false;
        const key = `${language}|${content}`;
        try {
            if (button) button.disabled = true;
            if (statusElement) statusElement.textContent = "正在准备语音…";
            let url = dualCache.get(key);
            if (!url) {
                const data = await post("/api/tts", {
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify({ text: content, language }),
                });
                url = data.audio_url;
                dualCache.set(key, url);
            }
            return await playUrl(url, button, statusElement);
        } catch (error) {
            if (statusElement) statusElement.textContent = error.message || "语音生成失败，请重试";
            else if (button) button.textContent = "播放失败，点我重试";
            return false;
        } finally {
            if (button) button.disabled = false;
        }
    }

    function safeElementPlay(audio, statusElement) {
        applyPlaybackRate();
        const playing = audio.play();
        if (playing) {
            playing.then(() => {
                if (statusElement) statusElement.textContent = "转换完成，正在播放译文";
            }).catch(() => {
                if (statusElement) statusElement.textContent = "转换完成。浏览器限制自动播放，请点“重播译文”。";
            });
        }
    }

    try {
        currentRate = Number(localStorage.getItem("meyeh-speech-rate")) || 1;
        if (![1, .85, .7].includes(currentRate)) currentRate = 1;
        highContrast.checked = localStorage.getItem("meyeh-high-contrast") === "1";
    } catch { /* 使用默认设置 */ }
    speechRate.value = String(currentRate);
    document.documentElement.classList.toggle("high-contrast", highContrast.checked);
    applyPlaybackRate();
    for (const audio of [voiceAudio, resultAudio, resultAudioMandarin]) {
        audio.addEventListener("play", applyPlaybackRate);
    }
    speechRate.addEventListener("change", () => {
        currentRate = Number(speechRate.value) || 1;
        applyPlaybackRate();
        try { localStorage.setItem("meyeh-speech-rate", String(currentRate)); } catch { /* 本页仍生效 */ }
    });
    highContrast.addEventListener("change", () => {
        document.documentElement.classList.toggle("high-contrast", highContrast.checked);
        try { localStorage.setItem("meyeh-high-contrast", highContrast.checked ? "1" : "0"); } catch { /* 本页仍生效 */ }
    });

    // 粤伴生活：第一次提示，第二次确认；捕获阶段阻止原功能先执行
    let companionPendingButton = null;
    let companionHintGeneration = 0;
    const confirmHint = document.createElement("p");
    confirmHint.id = "confirm-hint";
    confirmHint.setAttribute("role", "status");
    confirmHint.hidden = true;
    document.body.append(confirmHint);
    function currentMode() {
        return document.getElementById("view-chat").dataset.currentMode || "companion";
    }
    function companionHintText(button) {
        if (button.dataset.companionHint) return button.dataset.companionHint;
        if (button.dataset.mode === "learning") return "切换到粤学模式";
        if (button.dataset.mode === "companion") return "切换到粤伴生活";
        if (button.classList.contains("hold-button")) return "按住说话，松开转换";
        const label = button.getAttribute("aria-label") || button.textContent.trim().replace(/\s+/g, " ");
        return label || "这个按钮";
    }
    function resetCompanionConfirmation() {
        companionHintGeneration += 1;
        if (companionPendingButton) companionPendingButton.classList.remove("awaiting-confirm");
        companionPendingButton = null;
        confirmHint.hidden = true;
        stopDualPlayback();
    }
    async function playCompanionHint(text, generation) {
        try {
            const key = `yue|${text}`;
            let url = dualCache.get(key);
            if (!url) {
                const data = await post("/api/tts", {
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify({ text, language: "yue" }),
                });
                url = data.audio_url;
                dualCache.set(key, url);
            }
            if (generation !== companionHintGeneration) return;
            await playUrl(url);
        } catch (error) {
            if (generation === companionHintGeneration) {
                confirmHint.textContent = `提示音播放失败：${error.message}。再点一次仍可确认。`;
                confirmHint.hidden = false;
            }
        }
    }
    function armCompanionButton(button) {
        resetCompanionConfirmation();
        companionPendingButton = button;
        button.classList.add("awaiting-confirm");
        const hint = companionHintText(button);
        confirmHint.textContent = `再点一次确认：${hint}`;
        confirmHint.hidden = false;
        const generation = ++companionHintGeneration;
        playCompanionHint(hint, generation);
    }
    document.addEventListener("click", (event) => {
        if (currentMode() !== "companion") return;
        const button = event.target.closest("button, a[href]");
        if (!button || button.disabled || button.classList.contains("hold-button")) return;
        if (companionPendingButton === button) {
            resetCompanionConfirmation();
            return;
        }
        event.preventDefault();
        event.stopImmediatePropagation();
        armCompanionButton(button);
    }, true);
    document.addEventListener("pointerdown", (event) => {
        if (currentMode() !== "companion") return;
        const button = event.target.closest(".hold-button");
        if (!button || button.disabled) return;
        if (companionPendingButton === button) {
            resetCompanionConfirmation();
            return;
        }
        event.preventDefault();
        event.stopImmediatePropagation();
        armCompanionButton(button);
    }, true);
    document.addEventListener("keydown", (event) => {
        if (event.key === "Escape" && companionPendingButton) resetCompanionConfirmation();
        if (![" ","Enter"].includes(event.key) || currentMode() !== "companion") return;
        const button = event.target.closest?.(".hold-button");
        if (!button || button.disabled) return;
        if (companionPendingButton === button) {
            resetCompanionConfirmation();
            return;
        }
        event.preventDefault();
        event.stopImmediatePropagation();
        armCompanionButton(button);
    }, true);
    window.addEventListener("pagehide", resetCompanionConfirmation);

    // 模式切换：默认长者模式，刷新后恢复上次选择
    const modeTitle = document.getElementById("mode-title");
    const modeSubtitle = document.getElementById("mode-subtitle");
    function applyMode(mode, save = true) {
        if (save) closeFeature();
        resetCompanionConfirmation();
        const learning = mode === "learning";
        document.getElementById("companion-home").hidden = learning;
        document.getElementById("learning-home").hidden = !learning;
        document.getElementById("view-chat").dataset.currentMode = learning ? "learning" : "companion";
        document.documentElement.dataset.mode = learning ? "learning" : "companion";
        modeTitle.textContent = learning ? "粤学模式" : "粤伴生活";
        modeSubtitle.textContent = learning ? "每日一句，边听边学。" : "听粤语、讲需要，办事好开口。";
        const sceneLocText = document.getElementById("scene-loc-text");
        if (sceneLocText) sceneLocText.textContent = learning ? "广州 · 西关骑楼" : "广州 · 西关";
        for (const item of document.querySelectorAll(".mode-switch [data-mode]")) {
            const active = item.dataset.mode === (learning ? "learning" : "companion");
            item.classList.toggle("active", active);
            item.setAttribute("aria-pressed", String(active));
        }
        if (save) {
            try { localStorage.setItem("meyeh-mode", learning ? "learning" : "companion"); } catch { /* 当前页仍生效 */ }
        }
        stopDualPlayback();
        window.scrollTo(0, 0);
    }
    for (const button of document.querySelectorAll(".mode-switch [data-mode]")) {
        button.addEventListener("click", () => applyMode(button.dataset.mode));
    }
    let initialMode = "companion";
    try {
        const savedMode = localStorage.getItem("meyeh-mode");
        if (["companion", "learning"].includes(savedMode)) initialMode = savedMode;
    } catch { /* 默认长者模式 */ }
    applyMode(initialMode, false);
    // 需要帮助：左侧选一句，右侧大字语音卡
    const helpData = [
        { key: "slow", tag: "讲慢一点", sub: "对方说得太快", yue: "唔該，講慢少少。", zh: "麻烦您说慢一点。" },
        { key: "look", tag: "帮我看一下", sub: "看不懂眼前的信息", yue: "唔該，幫我睇下呢個。", zh: "麻烦帮我看一下这个。" },
        { key: "again", tag: "再说一遍", sub: "刚才没有听清楚", yue: "唔該，再講一次。", zh: "麻烦您再说一遍。" },
    ];
    const helpList = document.getElementById("help-list");
    let helpCurrent = helpData[0];
    function renderHelpCard(item) {
        helpCurrent = item;
        document.getElementById("help-yue-inline").textContent = item.yue;
        document.getElementById("help-zh-inline").textContent = item.zh;
        for (const button of helpList.querySelectorAll("[data-help-key]")) {
            button.classList.toggle("active", button.dataset.helpKey === item.key);
        }
    }
    for (const item of helpData) {
        const button = document.createElement("button");
        button.type = "button";
        button.className = "mode-item";
        button.dataset.helpKey = item.key;
        const body = document.createElement("span");
        body.className = "mode-item-body";
        const strong = document.createElement("strong");
        strong.textContent = item.tag;
        const small = document.createElement("small");
        small.textContent = item.sub;
        body.append(strong, small);
        const arrow = document.createElement("span");
        arrow.className = "mode-item-arrow";
        arrow.setAttribute("aria-hidden", "true");
        arrow.textContent = "›";
        button.append(body, arrow);
        button.addEventListener("click", () => renderHelpCard(item));
        helpList.append(button);
    }
    renderHelpCard(helpData[0]);
    document.getElementById("help-play-inline").addEventListener("click", (event) => {
        speakText(helpCurrent.yue, "yue", event.currentTarget);
    });
    document.getElementById("help-big-inline").addEventListener("click", () => {
        openBigCard([
            { label: "粤语", text: helpCurrent.yue },
            { label: "普通话", text: helpCurrent.zh },
        ]);
    });

    // 生活场景子页：医院沟通 / 买菜购物 / 出行问路
    const hospitalData = {
        express: { tag: "表达不适", items: [
            { chip: "头晕", yue: "医生，我有啲头晕。", zh: "医生，我有点头晕。" },
            { chip: "肚痛", yue: "医生，我个肚好痛。", zh: "医生，我肚子很痛。" },
            { chip: "喉咙痛", yue: "医生，我喉咙好痛。", zh: "医生，我喉咙很痛。" },
        ] },
        listen: { tag: "听医生讲", items: [
            { chip: "问症状", yue: "邊度唔舒服呀？", zh: "你哪里不舒服？" },
            { chip: "问时间", yue: "幾時開始唔舒服呀？", zh: "什么时候开始不舒服的？" },
            { chip: "问用药", yue: "有冇食緊藥呀？", zh: "你有在吃药吗？" },
        ] },
        tell: { tag: "我想告诉医生", items: [
            { chip: "说明症状", yue: "我頭暈，想睇醫生。", zh: "我头晕，想看医生。" },
            { chip: "说明过敏", yue: "我對呢隻藥過敏。", zh: "我对这种药过敏。" },
            { chip: "询问取药", yue: "唔該，喺邊度交費攞藥？", zh: "请问在哪里缴费取药？" },
        ] },
    };
    let hospMode = "express";
    let hospIndex = 0;
    function renderHospital() {
        const group = hospitalData[hospMode];
        const item = group.items[hospIndex];
        document.getElementById("hosp-tag").textContent = group.tag;
        for (const button of document.querySelectorAll("[data-hosp-mode]")) {
            button.classList.toggle("active", button.dataset.hospMode === hospMode);
        }
        const chips = document.getElementById("hosp-chips");
        chips.replaceChildren();
        group.items.forEach((entry, index) => {
            const chip = document.createElement("button");
            chip.type = "button";
            chip.className = "chip";
            chip.textContent = entry.chip;
            chip.classList.toggle("active", index === hospIndex);
            chip.addEventListener("click", () => { hospIndex = index; renderHospital(); });
            chips.append(chip);
        });
        document.getElementById("hosp-yue").textContent = item.yue;
        document.getElementById("hosp-zh").textContent = item.zh;
        const play = document.getElementById("hosp-play");
        play.dataset.text = item.zh;
        play.dataset.lang = "zh";
    }
    for (const button of document.querySelectorAll("[data-hosp-mode]")) {
        button.addEventListener("click", () => { hospMode = button.dataset.hospMode; hospIndex = 0; renderHospital(); });
    }
    document.getElementById("hosp-big").addEventListener("click", () => {
        openBigCard([
            { label: "粤语", text: document.getElementById("hosp-yue").textContent },
            { label: "普通话", text: document.getElementById("hosp-zh").textContent },
        ]);
    });
    renderHospital();

    const shoppingData = {
        price: { tag: "问价格", yue: "呢个几多钱一斤呀？", jyutping: "ni1 go3 gei2 do1 cin2 jat1 gan1 aa3?", zh: "这个多少钱一斤？" },
        name: { tag: "问名称", yue: "呢个叫咩名呀？", jyutping: "ni1 go3 giu3 me1 meng2 aa3?", zh: "这个叫什么名字？" },
        weight: { tag: "问斤两", yue: "唔该帮我秤一斤。", jyutping: "m4 goi1 bong1 ngo5 cing3 jat1 gan1.", zh: "麻烦帮我称一斤。" },
    };
    let shopKey = "price";
    function renderShopping() {
        const item = shoppingData[shopKey];
        document.getElementById("shop-tag").textContent = item.tag;
        document.getElementById("shop-yue").textContent = item.yue;
        document.getElementById("shop-jyutping").textContent = item.jyutping;
        document.getElementById("shop-zh").textContent = item.zh;
        const yueButton = document.getElementById("shop-play-yue");
        yueButton.dataset.text = item.yue;
        yueButton.dataset.lang = "yue";
        const zhButton = document.getElementById("shop-play-zh");
        zhButton.dataset.text = item.zh;
        zhButton.dataset.lang = "zh";
        for (const button of document.querySelectorAll("[data-shop]")) {
            button.classList.toggle("active", button.dataset.shop === shopKey);
        }
    }
    for (const button of document.querySelectorAll("[data-shop]")) {
        button.addEventListener("click", () => { shopKey = button.dataset.shop; renderShopping(); });
    }
    renderShopping();

    const travelQuestions = [
        { tag: "问公交路线", yue: "唔該，我應該搭邊架巴士？", zh: "请问，我应该坐哪路公交车？" },
        { tag: "问地铁入口", yue: "唔該，地鐵站入口喺邊度？", zh: "请问，地铁站入口在哪里？" },
        { tag: "问下车地点", yue: "唔該，我喺邊個站落車呀？", zh: "请问，我在哪一站下车？" },
    ];
    (function renderTravel() {
        const list = document.getElementById("travel-list");
        list.replaceChildren();
        for (const item of travelQuestions) {
            const li = document.createElement("li");
            li.className = "travel-item";
            const body = document.createElement("div");
            body.className = "travel-item-body";
            const tag = document.createElement("p");
            tag.className = "travel-item-tag";
            tag.textContent = item.tag;
            const yue = document.createElement("p");
            yue.className = "travel-item-yue";
            yue.textContent = item.yue;
            const zh = document.createElement("p");
            zh.className = "travel-item-zh";
            zh.textContent = item.zh;
            body.append(tag, yue, zh);
            const play = document.createElement("button");
            play.type = "button";
            play.className = "voice-button";
            play.dataset.lang = "yue";
            play.dataset.text = item.yue;
            play.textContent = "听粤语";
            play.addEventListener("click", () => speakText(item.yue, "yue", play));
            li.append(body, play);
            list.append(li);
        }
    })();

    // 拍照通知：识别 → 可编辑核对 → 粤语讲解与有依据的注意事项
    const noticeImage = document.getElementById("notice-image");
    const noticeText = document.getElementById("notice-text");
    const noticeOcr = document.getElementById("notice-ocr");
    const noticeExplain = document.getElementById("notice-explain");
    const noticeOcrStatus = document.getElementById("notice-ocr-status");
    const noticeExplainStatus = document.getElementById("notice-explain-status");
    document.getElementById("notice-edit").addEventListener("click", () => noticeText.focus());
    let noticePreviewUrl = "";
    noticeImage.addEventListener("change", () => {
        const file = noticeImage.files[0];
        noticeOcr.disabled = !file;
        const empty = document.querySelector(".notice-photo-empty");
        if (empty) empty.hidden = Boolean(file);
        if (!file) return;
        if (noticePreviewUrl) URL.revokeObjectURL(noticePreviewUrl);
        noticePreviewUrl = URL.createObjectURL(file);
        const preview = document.getElementById("notice-preview");
        preview.src = noticePreviewUrl;
        preview.hidden = false;
        document.getElementById("notice-image-name").textContent = `已选择：${file.name}`;
        noticeOcrStatus.textContent = "可以开始识别，原有文字不会被清除。";
    });
    noticeOcr.addEventListener("click", async () => {
        const file = noticeImage.files[0];
        if (!file || noticeOcr.disabled) return;
        const form = new FormData();
        form.append("image", file);
        noticeOcr.disabled = true;
        noticeOcrStatus.textContent = "正在识别图片文字…";
        try {
            const data = await post("/api/ocr", { body: form });
            noticeText.value = data.text || "";
            noticeExplain.disabled = !noticeText.value.trim();
            noticeOcrStatus.textContent = "识别完成，请核对并修改原文。";
            noticeText.focus();
        } catch (error) {
            noticeOcrStatus.textContent = `识别失败：${error.message}。已录入的文字仍保留，可手动修改。`;
        } finally {
            noticeOcr.disabled = false;
        }
    });
    noticeText.addEventListener("input", () => { noticeExplain.disabled = !noticeText.value.trim(); });
    noticeExplain.addEventListener("click", async () => {
        const text = noticeText.value.trim();
        if (!text || noticeExplain.disabled) return;
        noticeExplain.disabled = true;
        noticeExplainStatus.textContent = "正在生成通俗粤语讲解…";
        try {
            const data = await post("/api/notice", {
                headers: { "Content-Type": "application/json" }, body: JSON.stringify({ text }),
            });
            document.getElementById("notice-yue").textContent = data.explanation_yue;
            document.getElementById("notice-play").dataset.text = data.explanation_yue;
            for (const field of ["time", "location", "amount"]) {
                document.getElementById(`notice-${field}`).textContent = data[field] || "未说明";
            }
            const notes = document.getElementById("notice-notes");
            notes.replaceChildren();
            const validNotes = Array.isArray(data.notes) ? data.notes : [];
            if (!validNotes.length) {
                const item = document.createElement("li"); item.textContent = "未说明"; notes.append(item);
            } else {
                for (const note of validNotes) {
                    const item = document.createElement("li");
                    item.textContent = note.evidence ? `${note.text}（原文：${note.evidence}）` : note.text;
                    notes.append(item);
                }
            }
            document.getElementById("notice-result").hidden = false;
            noticeExplainStatus.textContent = "讲解已生成，可播放或重播。";
        } catch (error) {
            noticeExplainStatus.textContent = `生成失败：${error.message}。原文已保留，可重试。`;
        } finally {
            noticeExplain.disabled = false;
        }
    });

    // 每日一句、听音猜乡音、连续打卡
    const dailyEntries = [
        ["早晨，今日好天呀。", "早上好，今天天气很好。", "zou2 san4, gam1 jat6 hou2 tin1 aa3.", "早上遇见邻居、朋友时打招呼。"],
        ["你食咗饭未呀？", "你吃饭了吗？", "nei5 sik6 zo2 faan6 mei6 aa3?", "熟人之间日常问候。"],
        ["唔该，请问地铁站喺边度？", "请问，地铁站在哪里？", "m4 goi1, cing2 man6 dei6 tit3 zaam6 hai2 bin1 dou6?", "外出问路和乘坐公共交通。"],
    ];
    const now = new Date();
    const dayIndex = Math.floor((now - new Date(now.getFullYear(), 0, 0)) / 86400000) % dailyEntries.length;
    const daily = dailyEntries[dayIndex];
    document.getElementById("daily-date").textContent = `${now.getFullYear()}-${String(now.getMonth()+1).padStart(2,"0")}-${String(now.getDate()).padStart(2,"0")}`;
    for (const [id, value] of [["daily-yue",daily[0]],["daily-zh",daily[1]],["daily-jyutping",daily[2]],["daily-scene",daily[3]]]) {
        document.getElementById(id).textContent = value;
    }
    document.getElementById("daily-play").dataset.text = daily[0];

    function localDateKey(date) {
        return `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,"0")}-${String(date.getDate()).padStart(2,"0")}`;
    }
    function readStudy() {
        try { return JSON.parse(localStorage.getItem("meyeh-study")) || { last: "", streak: 0 }; }
        catch { return { last: "", streak: 0 }; }
    }
    function renderStudy() {
        const study = readStudy();
        document.getElementById("study-streak").textContent = Number(study.streak) || 0;
        document.getElementById("study-today").textContent = study.last === localDateKey(new Date()) ? "今天已打卡" : "今天未打卡";
    }
    function readLearningHistory() {
        try {
            const saved = JSON.parse(localStorage.getItem("meyeh-learning-history"));
            return Array.isArray(saved) ? saved.filter(item => item && typeof item.yue === "string" && typeof item.zh === "string") : [];
        } catch { return []; }
    }
    function renderLearningHistory() {
        const items = readLearningHistory();
        const container = document.getElementById("learning-history-list");
        container.replaceChildren();
        document.getElementById("learning-history-empty").hidden = items.length > 0;
        let previousGroup = "";
        for (const item of items) {
            const group = dateGroupLabel(item.time);
            if (group !== previousGroup) {
                const heading = document.createElement("h3");
                heading.className = "history-date";
                heading.textContent = group;
                container.append(heading);
                previousGroup = group;
            }
            const card = document.createElement("article");
            card.className = "learning-record";
            const icon = document.createElement("img");
            icon.src = "/static/icons/feature-shopping.svg";
            icon.alt = "";
            const body = document.createElement("div");
            const scene = document.createElement("span");
            scene.className = "record-scene";
            scene.textContent = item.scene || "听音猜乡音";
            const yue = document.createElement("strong");
            yue.textContent = item.yue;
            const zh = document.createElement("p");
            zh.textContent = item.zh;
            body.append(scene, yue, zh);
            const replay = document.createElement("button");
            replay.type = "button";
            replay.className = "voice-button";
            replay.textContent = "听粤语";
            replay.addEventListener("click", () => speakText(item.yue, "yue", replay));
            card.append(icon, body, replay);
            container.append(card);
        }
    }
    function recordLearning(question) {
        const items = readLearningHistory();
        const today = localDateKey(new Date());
        if (items.some(item => localDateKey(new Date(item.time)) === today && item.yue === question.yue)) return;
        items.unshift({ yue: question.yue, zh: question.zh, scene: "听音猜乡音", time: new Date().toISOString() });
        try { localStorage.setItem("meyeh-learning-history", JSON.stringify(items.slice(0, 50))); } catch { /* 当前页仍可查看 */ }
        renderLearningHistory();
    }
    for (const button of document.querySelectorAll("[data-history-tab]")) {
        button.addEventListener("click", () => {
            const learning = button.dataset.historyTab === "learning";
            document.getElementById("learning-history-panel").hidden = !learning;
            document.getElementById("translation-history-panel").hidden = learning;
            for (const tab of document.querySelectorAll("[data-history-tab]")) {
                const active = tab === button;
                tab.classList.toggle("active", active);
                tab.setAttribute("aria-selected", String(active));
            }
        });
    }
    const featurePage = document.createElement("section");
    featurePage.className = "view feature-page";
    featurePage.hidden = true;
    views.chat.after(featurePage);
    const featureHero = document.createElement("section");
    featureHero.className = "feature-hero";
    const featureHeroTag = document.createElement("p");
    featureHeroTag.className = "scene-loc";
    featureHeroTag.textContent = "粤伴生活";
    const featureTitle = document.createElement("h1");
    featureTitle.className = "feature-title";
    featureTitle.tabIndex = -1;
    const featureSubtitle = document.createElement("p");
    featureSubtitle.className = "feature-subtitle";
    const featureArt = document.createElement("span");
    featureArt.className = "scene-hero-art";
    featureArt.setAttribute("aria-hidden", "true");
    featureHero.append(featureHeroTag, featureTitle, featureSubtitle, featureArt);

    const featureFooter = document.createElement("div");
    featureFooter.className = "page-bar";
    const featureBack = document.createElement("button");
    featureBack.type = "button";
    featureBack.className = "page-bar-path page-bar-back";
    const featureFooterLink = document.createElement("button");
    featureFooterLink.type = "button";
    featureFooterLink.className = "page-bar-link";
    featureFooter.append(featureBack, featureFooterLink);
    featurePage.append(featureHero);

    const featureMeta = {
        "daily-card": { title: "每日一句", subtitle: "每天一句，慢慢讲，慢慢学。" },
        workspace: { title: "语音翻译", subtitle: "按住说话，松开转换，两种方向都能用。" },
        "quiz-card": { title: "听音猜乡音", subtitle: "听一句粤语，选出它的普通话意思。" },
        "slang-card": { title: "粤语梗百科", subtitle: "看懂街坊常讲的地道表达。" },
        "social-card": { title: "粤语社交翻译官", subtitle: "同一句话，换个场合讲。" },
        "culture-card": { title: "广府文化与粤语", subtitle: "早茶、粤剧与骑楼故事。" },
        notice: { title: "拍照听通知", subtitle: "拍下纸上的字，听一遍粤语通知。" },
        hospital: { title: "医院沟通", subtitle: "把不舒服的地方讲清楚，也听懂医生的提问。" },
        shopping: { title: "买菜购物", subtitle: "问价钱、讲斤两，在街市也能说得明白。" },
        travel: { title: "出行问路", subtitle: "问方向、找车站，把要去的地方说清楚。" },
        help: { title: "需要帮助", subtitle: "点选一句求助话，播放或放大给对方看。" },
        translate: { title: "面对面翻译", subtitle: "你讲粤语，对方讲普通话，轮流按住说话。" },
    };
    const homeVisibleFeatures = new Set(["daily-card", "workspace"]);
    const features = new Map();
    let activeFeature = null;
    let featureScrollY = 0;
    for (const button of document.querySelectorAll("[data-feature], [data-learning-target]")) {
        const learning = Boolean(button.dataset.learningTarget);
        const key = button.dataset.feature || button.dataset.learningTarget;
        const panel = learning ? document.getElementById(key) : document.getElementById(`${key}-panel`);
        if (!panel) continue;
        const homeHidden = !homeVisibleFeatures.has(key);
        const existing = features.get(key);
        if (existing) {
            existing.button = button;
        } else {
            panel.hidden = homeHidden;
            features.set(key, { button, panel, learning, homeHidden, slot: null });
        }
        button.addEventListener("click", () => {
            if (activeFeature?.panel === panel) return;
            openFeature(key);
        });
    }
    function openFeature(key) {
        const url = new URL(location.href);
        url.searchParams.set("feature", key);
        window.history.pushState({ fromFeatureHome: true }, "", url);
        renderFeatureRoute();
    }
    function restoreActivePanel() {
        if (!activeFeature?.slot) return;
        activeFeature.slot.replaceWith(activeFeature.panel);
        activeFeature.panel.hidden = activeFeature.homeHidden;
        activeFeature.slot = null;
    }
    function closeFeature() {
        if (!activeFeature) return;
        const trigger = activeFeature.button;
        restoreActivePanel();
        activeFeature = null;
        featurePage.hidden = true;
        featurePage.classList.remove("active", "learning-feature-page");
        delete featurePage.dataset.feature;
        views.chat.hidden = false;
        views.chat.classList.add("active");
        document.title = "咩都通";
        const url = new URL(location.href);
        url.searchParams.delete("feature");
        window.history.replaceState(null, "", url);
        window.scrollTo(0, featureScrollY);
        trigger?.focus({ preventScroll: true });
    }
    function renderFeatureRoute() {
        const key = new URL(location.href).searchParams.get("feature");
        const entry = features.get(key);
        resetCompanionConfirmation();
        if (!entry) {
            closeFeature();
            return;
        }
        if (!activeFeature) featureScrollY = window.scrollY;
        else restoreActivePanel();
        activeFeature = entry;
        applyMode(entry.learning ? "learning" : "companion", false);
        for (const view of Object.values(views)) {
            view.hidden = true;
            view.classList.remove("active");
        }
        entry.slot = document.createComment(`feature-${key}`);
        entry.panel.before(entry.slot);
        featurePage.append(entry.panel);
        entry.panel.hidden = false;
        featurePage.dataset.feature = key;
        featurePage.classList.toggle("learning-feature-page", entry.learning);
        featurePage.hidden = false;
        featurePage.classList.add("active");
        const meta = featureMeta[key] || { title: "功能详情", subtitle: "" };
        const modeLabel = entry.learning ? "粤学模式" : "粤伴生活";
        featureHeroTag.textContent = modeLabel;
        featureTitle.textContent = meta.title;
        featureSubtitle.textContent = meta.subtitle;
        document.title = `${meta.title} · 咩都通`;
        featureBack.textContent = `← ${modeLabel} / ${meta.title}`;
        if (entry.learning || key === "translate") {
            featureFooterLink.textContent = "返回首页 →";
            featureFooterLink.dataset.target = "home";
        } else {
            featureFooterLink.textContent = "面对面翻译 →";
            featureFooterLink.dataset.target = "translate";
        }
        featurePage.append(featureFooter);
        featureTitle.focus({ preventScroll: true });
        window.scrollTo(0, 0);
    }
    function goBackHome() {
        if (window.history.state?.fromFeatureHome) window.history.back();
        else closeFeature();
    }
    featureBack.addEventListener("click", goBackHome);
    featureFooterLink.addEventListener("click", () => {
        if (featureFooterLink.dataset.target === "home") goBackHome();
        else openFeature("translate");
    });
    window.addEventListener("popstate", renderFeatureRoute);
    renderFeatureRoute();
    renderLearningHistory();
    for (const button of document.querySelectorAll("#quiz-options button")) {
        button.addEventListener("click", () => {
            const status = document.getElementById("quiz-status");
            if (button.dataset.correct !== "true") {
                button.classList.add("wrong");
                status.textContent = "再想一想，可以重播题目。";
                return;
            }
            button.classList.add("correct");
            const study = readStudy();
            const today = localDateKey(new Date());
            if (study.last === today) {
                status.textContent = "回答正确！今天已经打卡，不重复累计。";
            } else {
                const yesterday = new Date(); yesterday.setDate(yesterday.getDate() - 1);
                study.streak = study.last === localDateKey(yesterday) ? (Number(study.streak) || 0) + 1 : 1;
                study.last = today;
                try { localStorage.setItem("meyeh-study", JSON.stringify(study)); } catch { /* 当前页仍显示 */ }
                status.textContent = "回答正确，乡音打卡成功！";
            }
            recordLearning();
            renderStudy();
        });
    }
    renderStudy();

    // 动态听音题库：首题来自当天每日一句，本轮后续题目不重复
    const quizQuestions = [
        { yue: daily[0], zh: daily[1], options: [daily[1], "请问多少钱？", "我要回家了"], explanation: `每日一句：${daily[3]}` },
        { yue: "呢個幾多錢？", zh: "这个多少钱？", options: ["今天下雨了吗？", "这个多少钱？", "我要回家了"], explanation: "幾多錢用于询问价格，呢個是这个。" },
        { yue: "唔該，去長壽路點行呀？", zh: "请问长寿路怎么走？", options: ["请问长寿路怎么走？", "长寿路有什么买？", "我想去长寿路吃饭"], explanation: "點行是怎么走，唔該表示礼貌地请问。" },
        { yue: "我唔舒服，想睇醫生。", zh: "我不舒服，想看医生。", options: ["我很舒服", "我不舒服，想看医生", "我想陪医生吃饭"], explanation: "唔舒服是不舒服，睇醫生是看医生。" },
        { yue: "請問幾錢？", zh: "请问多少钱？", options: ["请问现在几点？", "请问多少钱？", "请问在哪里？"], explanation: "幾錢是多少钱，是购物时的简短问法。" },
        { yue: "唔該，借歪。", zh: "麻烦让一让。", options: ["麻烦让一让", "麻烦借给我", "谢谢你等我"], explanation: "借歪是请别人让路，常用于人多或狭窄的地方。" },
        { yue: "得閒一齊飲茶。", zh: "有空一起喝茶。", options: ["现在一起上班", "有空一起喝茶", "明天一起看病"], explanation: "得閒是有空，一齊是一起，飲茶也可指广府早茶。" },
        { yue: "今日落雨，記得帶遮。", zh: "今天下雨，记得带伞。", options: ["今天出太阳，记得戴帽", "今天下雨，记得带伞", "今天刮风，记得关门"], explanation: "落雨是下雨，遮是雨伞，帶遮就是带伞。" },
        { yue: "唔該晒，你幫咗我好多。", zh: "非常感谢，你帮了我很多。", options: ["非常感谢，你帮了我很多", "对不起，我帮不了你", "再见，我要走了"], explanation: "唔該晒用于郑重道谢，幫咗是帮助了。" },
    ];
    const quizPlay = document.getElementById("quiz-play");
    const quizOptions = document.getElementById("quiz-options");
    const quizStatus = document.getElementById("quiz-status");
    const quizExplanation = document.getElementById("quiz-explanation");
    let currentQuizIndex = 0, quizNumber = 1, quizQueue = [];
    function fillQuizQueue() {
        quizQueue = quizQuestions.map((_, index) => index).filter(index => index !== currentQuizIndex);
        for (let i = quizQueue.length - 1; i > 0; i--) {
            const j = Math.floor(Math.random() * (i + 1));
            [quizQueue[i], quizQueue[j]] = [quizQueue[j], quizQueue[i]];
        }
    }
    function completeStudy(question) {
        const study = readStudy(), today = localDateKey(new Date());
        if (study.last === today) {
            quizStatus.textContent = "回答正确！今天已经打卡，不重复累计。";
        } else {
            const yesterday = new Date(); yesterday.setDate(yesterday.getDate() - 1);
            study.streak = study.last === localDateKey(yesterday) ? (Number(study.streak) || 0) + 1 : 1;
            study.last = today;
            try { localStorage.setItem("meyeh-study", JSON.stringify(study)); } catch { /* 当前页仍显示 */ }
            quizStatus.textContent = "回答正确，乡音打卡成功！";
        }
        recordLearning(question);
        renderStudy();
    }
    function renderQuiz() {
        const question = quizQuestions[currentQuizIndex];
        quizPlay.dataset.text = question.yue;
        quizPlay.setAttribute("aria-label", `播放粤语题目：${question.yue}`);
        quizOptions.replaceChildren();
        quizExplanation.textContent = "";
        quizStatus.textContent = `第 ${quizNumber} 题：先听粤语，再选普通话意思。`;
        question.options.forEach(option => {
            const button = document.createElement("button");
            button.type = "button";
            button.textContent = option;
            button.dataset.correct = String(option.replace(/[。！？!?]+$/g, "") === question.zh.replace(/[。！？!?]+$/g, ""));
            button.addEventListener("click", () => {
                if (button.dataset.correct !== "true") {
                    button.classList.add("wrong");
                    quizStatus.textContent = "再想一想，可以重播题目后重选。";
                    return;
                }
                button.classList.add("correct");
                for (const item of quizOptions.querySelectorAll("button")) item.disabled = true;
                quizExplanation.textContent = `答案解释：${question.explanation}`;
                completeStudy(question);
            });
            quizOptions.append(button);
        });
    }
    quizPlay.addEventListener("click", () => speakText(quizQuestions[currentQuizIndex].yue, "yue", quizPlay, quizStatus));
    document.getElementById("quiz-continue").addEventListener("click", () => {
        if (!quizQueue.length) fillQuizQueue();
        currentQuizIndex = quizQueue.shift();
        quizNumber += 1;
        renderQuiz();
    });
    fillQuizQueue();
    renderQuiz();

    // 广府文化卡片：返回列表后恢复浏览位置
    const cultureItems = {
        tea: { title: "广府早茶", intro: "早茶不只是喝茶，也是一家人边吃点心边聊天的生活方式。常见点心有虾饺、烧卖和叉烧包。", yue: "得閒一齊去飲茶。", zh: "有空一起喝早茶。" },
        polite: { title: "粤语礼貌用语", intro: "唔該可以表示请、麻烦或道谢；唔該晒语气更重，常用于感谢别人提供了帮助。", yue: "唔該晒你幫手。", zh: "非常感谢你帮忙。" },
        opera: { title: "粤剧", intro: "粤剧是广府重要戏曲艺术，唱念做打配合音乐、服饰和舞台身段，常见经典剧目有《帝女花》。", yue: "粵劇嘅唱腔好好聽。", zh: "粤剧的唱腔很好听。" },
        arcade: { title: "骑楼", intro: "骑楼底层向街退让形成长廊，可以遮阳避雨，在广州、佛山等地的旧街区很常见。", yue: "落雨都行得騎樓底。", zh: "下雨也可以走骑楼廊下。" },
    };
    let cultureScrollY = 0;
    for (const button of document.querySelectorAll("[data-culture]")) {
        button.addEventListener("click", () => {
            const item = cultureItems[button.dataset.culture];
            cultureScrollY = window.scrollY;
            document.getElementById("culture-title").textContent = item.title;
            document.getElementById("culture-intro").textContent = item.intro;
            document.getElementById("culture-yue").textContent = item.yue;
            document.getElementById("culture-zh").textContent = `普通话：${item.zh}`;
            document.getElementById("culture-play").onclick = event => speakText(item.yue, "yue", event.currentTarget);
            document.getElementById("culture-list").hidden = true;
            document.getElementById("culture-detail").hidden = false;
        });
    }
    document.getElementById("culture-back").addEventListener("click", () => {
        document.getElementById("culture-detail").hidden = true;
        document.getElementById("culture-list").hidden = false;
        window.scrollTo(0, cultureScrollY);
    });

    // 粤语社交翻译官
    document.getElementById("social-submit").addEventListener("click", async () => {
        const input = document.getElementById("social-input");
        const text = input.value.trim();
        const button = document.getElementById("social-submit");
        const status = document.getElementById("social-status");
        if (!text) { status.textContent = "请先输入一句普通话。"; return; }
        button.disabled = true;
        status.textContent = "正在生成两种粤语表达…";
        try {
            const data = await post("/api/social", {
                headers: { "Content-Type": "application/json" }, body: JSON.stringify({ text }),
            });
            for (const kind of ["friend", "polite"]) {
                document.getElementById(`social-${kind}-yue`).textContent = data[kind].yue;
                document.getElementById(`social-${kind}-jyutping`).textContent = data[kind].jyutping;
                document.getElementById(`social-${kind}-play`).dataset.text = data[kind].yue;
            }
            document.getElementById("social-result").hidden = false;
            status.textContent = "已生成，可分别播放。";
        } catch (error) {
            status.textContent = `生成失败：${error.message}。输入内容已保留。`;
        } finally { button.disabled = false; }
    });

    // 六段双语本地音频与离线缓存
    for (const button of document.querySelectorAll(".local-voice")) {
        button.addEventListener("click", () => playUrl(button.dataset.audio, button));
    }
    document.addEventListener("click", (event) => {
        if (event.target.closest(".voice-button")) dualAudio.pause();
    }, true);
    const offlineStatus = document.getElementById("offline-status");
    if ("serviceWorker" in navigator) {
        navigator.serviceWorker.register("/sw.js").then(() => navigator.serviceWorker.ready).then(() => {
            offlineStatus.textContent = "页面和六段常用语的普通话、粤语音频已可离线使用。";
        }).catch(() => {
            offlineStatus.textContent = "离线缓存未能启用；联网时仍可播放。手机离线功能需要 HTTPS。";
        });
    } else {
        offlineStatus.textContent = "当前浏览器不支持离线缓存，联网时仍可播放。";
    }

    // 面对面分屏与手动重播
    let latestTranslation = null;
    function updateLatest(cantonese) {
        const original = (cantonese ? recognizedText : recognizedTextMandarin).textContent;
        const translated = (cantonese ? translatedText : translatedTextMandarin).textContent;
        const audio = cantonese ? resultAudio : resultAudioMandarin;
        if (!original || !translated || translated.startsWith("等待") || !audio.getAttribute("src")) return;
        latestTranslation = { original, translated, audio: audio.getAttribute("src"), cantonese };
        (cantonese ? document.getElementById("replay-cantonese") : document.getElementById("replay-mandarin")).disabled = false;
    }
    for (const [node, cantonese] of [[resultAudio,true],[resultAudioMandarin,false]]) {
        new MutationObserver(() => updateLatest(cantonese)).observe(node, { attributes: true, attributeFilter: ["src"] });
    }
    document.getElementById("replay-cantonese").addEventListener("click", () => playUrl(resultAudio.src, document.getElementById("replay-cantonese"), audioStatus));
    document.getElementById("replay-mandarin").addEventListener("click", () => playUrl(resultAudioMandarin.src, document.getElementById("replay-mandarin"), audioStatusMandarin));
    const splitOverlay = document.getElementById("split-overlay");
    document.getElementById("split-open").addEventListener("click", () => {
        if (latestTranslation) {
            document.getElementById("split-top-text").textContent = latestTranslation.translated;
            document.getElementById("split-bottom-text").textContent = latestTranslation.original;
        }
        splitOverlay.hidden = false;
        document.body.classList.add("big-card-open");
    });
    document.getElementById("split-close").addEventListener("click", () => {
        splitOverlay.hidden = true;
        document.body.classList.remove("big-card-open");
        dualAudio.pause();
    });
    document.getElementById("split-top-replay").addEventListener("click", (event) => {
        if (latestTranslation) playUrl(latestTranslation.audio, event.currentTarget);
    });
    document.getElementById("split-bottom-replay").addEventListener("click", (event) => {
        if (latestTranslation) speakText(latestTranslation.original, latestTranslation.cantonese ? "yue" : "zh", event.currentTarget);
    });

    // 按住说话，松开提交；录音/权限/取消/后台均恢复按钮并释放麦克风
    const recordingFormats = ["audio/webm;codecs=opus", "audio/webm", "audio/mp4", "audio/ogg;codecs=opus"];
    function recordingExtension(type) {
        const value = String(type || "").toLowerCase();
        if (value.includes("mp4") || value.includes("aac")) return "m4a";
        if (value.includes("ogg") || value.includes("opus")) return "ogg";
        if (value.includes("wav")) return "wav";
        return "webm";
    }
    function microphoneMessage(error) {
        if (["NotAllowedError","PermissionDeniedError","SecurityError"].includes(error?.name)) return "麦克风权限被拒绝，请在浏览器设置中允许后重试";
        if (["NotFoundError","DevicesNotFoundError"].includes(error?.name)) return "没有找到可用的麦克风";
        if (["NotReadableError","TrackStartError"].includes(error?.name)) return "麦克风被其他程序占用，请关闭后重试";
        return "无法启动麦克风，请检查浏览器设置";
    }
    function setupRecorder({ button, status, cantonese, idleLabel, target }) {
        let state = "idle", stream = null, recorder = null, chunks = [], timer = 0;
        let startedAt = 0, pressed = false, requesting = false, interrupted = false, cancelled = false;
        const direction = target || (cantonese ? { source:"yue", target:"zh", original:recognizedText, translated:translatedText, audio:resultAudio, big:showBigCantonese, replay:document.getElementById("replay-cantonese"), memo:"cantonese", label:"粤语 → 普通话" }
            : { source:"zh", target:"yue", original:recognizedTextMandarin, translated:translatedTextMandarin, audio:resultAudioMandarin, big:showBigMandarin, replay:document.getElementById("replay-mandarin"), memo:"mandarin", label:"普通话 → 粤语" });
        function setStatus(message, error = false) { status.textContent = message; status.classList.toggle("record-error", error); }
        function ready() {
            state = "idle"; pressed = false; button.disabled = false;
            button.classList.remove("is-recording","is-busy");
            button.setAttribute("aria-pressed","false");
            button.textContent = idleLabel || (cantonese ? "按住说粤语" : "按住说普通话");
        }
        function stopTracks() { if (stream) { for (const track of stream.getTracks()) track.stop(); stream = null; } }
        function stopTimer() { clearInterval(timer); timer = 0; }
        function tick() {
            const seconds = Math.floor((Date.now()-startedAt)/1000);
            setStatus(`正在录音，松开转换 · ${String(Math.floor(seconds/60)).padStart(2,"0")}:${String(seconds%60).padStart(2,"0")}`);
        }
        async function start() {
            if (pressed || state !== "idle") return;
            pressed = true;
            if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === "undefined") {
                pressed = false; setStatus("当前浏览器不支持录音，请使用备用上传入口", true); return;
            }
            button.classList.add("is-busy"); setStatus("正在请求麦克风权限…"); requesting = true;
            let granted;
            try { granted = await navigator.mediaDevices.getUserMedia({ audio: true }); }
            catch (error) { requesting = false; ready(); setStatus(microphoneMessage(error), true); return; }
            requesting = false;
            if (!pressed || state !== "idle") {
                for (const track of granted.getTracks()) track.stop();
                ready(); setStatus(interrupted ? "页面切到后台，录音已取消，请重新按住" : "已松开，请重新按住按钮说话"); interrupted = false; return;
            }
            stream = granted;
            try {
                const mime = recordingFormats.find((type) => MediaRecorder.isTypeSupported(type));
                recorder = new MediaRecorder(stream, mime ? { mimeType: mime } : undefined);
                chunks = []; cancelled = false;
                recorder.addEventListener("dataavailable", (event) => { if (event.data?.size) chunks.push(event.data); });
                recorder.addEventListener("start", () => {
                    startedAt = Date.now(); state = "recording"; button.disabled = false;
                    button.classList.add("is-recording"); button.classList.remove("is-busy");
                    button.setAttribute("aria-pressed","true"); button.textContent = "正在录音，松开转换";
                    tick(); timer = setInterval(tick, 250);
                });
                recorder.addEventListener("stop", finish, { once:true });
                recorder.start();
            } catch { stopTracks(); ready(); setStatus("无法开始录音，请重试", true); }
        }
        async function finish() {
            stopTimer(); stopTracks();
            const type = recorder?.mimeType || chunks[0]?.type || "audio/webm";
            const blob = new Blob(chunks, { type });
            const duration = startedAt ? Date.now()-startedAt : 0;
            chunks = []; recorder = null; startedAt = 0;
            const wasCancelled = cancelled; cancelled = false;
            if (wasCancelled) { ready(); setStatus("录音已取消，请重新按住按钮"); return; }
            if (duration < 600 || !blob.size) { ready(); setStatus("录音太短，请按住多说几句再松开", true); return; }
            const file = new File([blob], `recording-${Date.now()}.${recordingExtension(blob.type)}`, { type: blob.type });
            state = "converting"; button.disabled = true; button.classList.remove("is-recording"); button.classList.add("is-busy"); button.textContent = "正在转换…";
            setStatus("正在转换，请稍候…");
            const form = new FormData(); form.append("audio", file); form.append("source_lang", direction.source); form.append("target_lang", direction.target);
            try {
                const data = await post("/api/pipeline", { body: form });
                direction.original.textContent = data.asr_text;
                direction.translated.textContent = data.translated_text;
                direction.audio.src = data.audio_url;
                if (direction.big) direction.big.disabled = false;
                if (direction.replay) direction.replay.disabled = false;
                remember(direction.label, data.translated_text, data.asr_text, data.audio_url);
                if (direction.memo) prepareMemo(direction.memo, data.asr_text);
                if (!target) updateLatest(cantonese);
                setStatus("转换完成"); safeElementPlay(direction.audio, status);
            } catch (error) { setStatus(error.message || "转换失败，请重试", true); }
            finally { ready(); }
        }
        function release() { if (!pressed) return; pressed = false; if (state === "recording" && recorder?.state !== "inactive") recorder.stop(); }
        function cancel(message = "录音已取消，请重新按住按钮") {
            if (state === "converting") return;
            pressed = false;
            if (state === "recording" && recorder?.state !== "inactive") { cancelled = true; recorder.stop(); }
            else { interrupted = requesting; ready(); if (message) setStatus(message); }
        }
        button.addEventListener("pointerdown", (event) => {
            if (event.pointerType === "mouse" && event.button !== 0) return;
            event.preventDefault();
            try { button.setPointerCapture(event.pointerId); } catch { /* 某些浏览器不支持 */ }
            start();
        });
        button.addEventListener("pointerup", (event) => { event.preventDefault(); release(); });
        button.addEventListener("pointercancel", (event) => { event.preventDefault(); cancel(); });
        button.addEventListener("contextmenu", (event) => event.preventDefault());
        button.addEventListener("keydown", (event) => { if (event.code === "Space") { event.preventDefault(); if (!event.repeat) start(); } });
        button.addEventListener("keyup", (event) => { if (event.code === "Space") { event.preventDefault(); release(); } });
        document.addEventListener("visibilitychange", () => {
            if (!document.hidden) return;
            if (state === "recording") cancel("页面切到后台，录音已取消，请重新按住");
            else if (requesting) { interrupted = true; pressed = false; }
        });
    }
    setupRecorder({ button:document.getElementById("record-cantonese"), status:document.getElementById("record-status-cantonese"), cantonese:true });
    setupRecorder({ button:document.getElementById("record-mandarin"), status:document.getElementById("record-status-mandarin"), cantonese:false });
    const faceTargetYue = { source:"yue", target:"zh", original:document.getElementById("face-yue-original"), translated:document.getElementById("face-yue-translated"), audio:document.getElementById("face-audio-yue"), label:"粤语 → 普通话" };
    const faceTargetZh = { source:"zh", target:"yue", original:document.getElementById("face-zh-original"), translated:document.getElementById("face-zh-translated"), audio:document.getElementById("face-audio-zh"), label:"普通话 → 粤语" };
    setupRecorder({ button:document.getElementById("face-record-yue"), status:document.getElementById("face-status-yue"), cantonese:true, idleLabel:"按住说粤语", target:faceTargetYue });
    setupRecorder({ button:document.getElementById("face-record-zh"), status:document.getElementById("face-status-zh"), cantonese:false, idleLabel:"按住说普通话", target:faceTargetZh });
    for (const button of document.querySelectorAll(".speak-mini")) {
        button.addEventListener("click", () => {
            const textNode = document.getElementById(button.dataset.speak);
            if (textNode) speakText(textNode.textContent, button.dataset.lang, button);
        });
    }

});
function renderMemoItems(container, items) {
    container.replaceChildren();

    if (items.length === 0) {
        container.textContent = "这段原文没有可展示的办事事项。";
        return;
    }

    const list = document.createElement("ol");
    for (const item of items) {
        const entry = document.createElement("li");
        const rows = [
            ["时间", item.time.value],
            ["地点", item.location.value],
            ["材料", item.materials.value.join("、")],
            ["费用", item.fee.value]
        ];

        for (const [label, value] of rows) {
            const line = document.createElement("div");
            line.textContent = `${label}：${value}`;
            entry.append(line);
        }
        list.append(entry);
    }
    container.append(list);
}
function prepareMemo(direction, text) {
    const button = document.getElementById(`memo-from-${direction}`);
    const output = document.getElementById(`memo-result-from-${direction}`);
    output.replaceChildren();
    button.disabled = !text?.trim();

    async function generateMemo() {
        button.disabled = true;
        output.textContent = "正在生成备忘…";

        try {
            const response = await fetch("/api/memo", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ text })
            });
            const data = await response.json();
            if (!response.ok || data.ok === false) {
                throw new Error(data.error || "生成失败，请重试。");
            }
            if (!Array.isArray(data.items)) {
                throw new Error("返回的备忘格式有误，请重试。");
            }
            if (button.onclick === generateMemo) {
                renderMemoItems(output, data.items);
            }
        } catch (error) {
            if (button.onclick === generateMemo) {
                output.textContent = error.message || "生成失败，请重试。";
            }
        } finally {
            if (button.onclick === generateMemo) button.disabled = false;
        }
    }

    button.onclick = generateMemo;
}
