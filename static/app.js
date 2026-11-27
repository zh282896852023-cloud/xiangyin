
document.addEventListener("DOMContentLoaded", () => {
    // 获取页面元素
    const tabCantonese = document.getElementById("tab-cantonese");
    const tabMandarin = document.getElementById("tab-mandarin");

    const panelCantonese = document.getElementById("panel-cantonese");
    const panelMandarin = document.getElementById("panel-mandarin");

    const audioFile = document.getElementById("audio-file");
    const fileName = document.getElementById("file-name");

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

        if (!file) {
            fileName.textContent = "尚未选择文件";
            return;
        }

        // 检查是否为音频文件
        if (!file.type.startsWith("audio/")) {
            fileName.textContent = "文件格式不正确，请选择音频文件";
            audioFile.value = "";
            return;
        }

        // 显示文件名称
        fileName.textContent = "已选择：" + file.name;
    });
});
