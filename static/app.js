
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

    function renderHistory() {
        historyList.replaceChildren();
        history.forEach((item, index) => {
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

            const actions = document.createElement("div");
            actions.className = "history-actions";
            const deleteButton = createActionButton("delete", "删除", index);
            deleteButton.classList.add("danger");
            actions.append(
                createActionButton("detail", "查看详情", index),
                createActionButton("zoom", "放大译文", index),
                deleteButton
            );

            row.append(head, result, actions);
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

    function remember(direction, result, source) {
        history = [{
            direction,
            result,
            source: typeof source === "string" ? source : "",
            time: new Date().toISOString(),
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
        else if (action === "delete") deleteHistory(index);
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
            remember("粤语 → 普通话", data.translated_text, data.asr_text);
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
            remember("普通话 → 粤语", data.translated_text, data.asr_text);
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
    todoList = addLocalList(views.history, "办事待办", ["待办事项"], true);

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