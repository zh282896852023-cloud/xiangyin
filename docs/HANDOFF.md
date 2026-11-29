# 乡音无界（XiangYin）AI 服务交接说明

本文件说明 AI 服务与 Flask 集成的当前状态，供团队审查、前端对接与后续完善使用。

## 1. 安装与启动

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
```

复制 `.env.example` 为项目根目录 `.env`，填入真实的 `DASHSCOPE_API_KEY`（不要提交 `.env`）。

启动服务：

```powershell
.\.venv\Scripts\python.exe app.py
# 默认监听 http://127.0.0.1:5000（debug 关闭）
```

当前启动方式仅适合本地开发；生产部署需使用 WSGI 服务器。

## 2. 环境变量名称（不含真实值）

| 变量 | 用途 |
|---|---|
| `DASHSCOPE_API_KEY` | 百炼 API Key，必填 |
| `DASHSCOPE_BASE_URL` | OpenAI 兼容地址，如 `https://dashscope.aliyuncs.com/compatible-mode/v1` |
| `DASHSCOPE_REGION` | 地域，如 `cn-beijing`，用于推导 TTS 接口域名 |
| `LLM_MODEL` | 翻译模型，缺省 `qwen3.8-flash` |
| `ASR_MODEL` | 语音识别模型，缺省 `qwen3-asr-flash` |

说明：`.env.example` 中的 `TTS_MODEL`、`CANTONESE_VOICE`、`MANDARIN_VOICE` 当前代码未读取；TTS 固定使用 `qwen3-tts-flash`，音色固定为粤语 `Kiki`、普通话 `Serena`。

## 3. 现有接口

所有接口失败时统一返回 `{"ok": false, "error": "错误信息"}`；pipeline 额外返回 `stage` 字段。

### GET /health

健康检查。

```json
{"ok": true, "status": "healthy"}
```

### POST /api/asr

multipart/form-data：

- `audio`：音频文件（必填，≤10MB）
- `language`：语种，默认 `yue`（粤语）

成功返回：

```json
{"ok": true, "text": "识别出的文字"}
```

### POST /api/translate

JSON 请求：

```json
{"text": "唔该晒", "source_lang": "cantonese", "target_lang": "mandarin"}
```

成功返回：

```json
{"ok": true, "text": "谢谢"}
```

语言别名支持：`cantonese` / `yue` / `粤语` / `广东话`；`mandarin` / `zh` / `zh-cn` / `cmn` / `普通话` / `国语`。

### POST /api/pipeline

上传音频后依次执行 ASR → 文本转换 → TTS，一次请求返回全部结果。

multipart/form-data：

- `audio`：音频文件（必填，≤10MB）
- `source_lang`：默认 `yue`
- `target_lang`：默认 `zh`；TTS 音色跟随该值

成功返回：

```json
{
  "ok": true,
  "asr_text": "你好，我想問一下附近嘅社區服務中心喺邊度。",
  "translated_text": "你好，我想问一下附近的社区服务中心在哪里。",
  "audio_url": "/api/audio/tts_20261127_155413_4efb38f4.wav"
}
```

失败示例：

```json
{"ok": false, "error": "语音识别失败", "stage": "asr"}
```

`stage` 取值：`input`（请求参数/文件问题）、`asr`、`translate`、`tts`、`internal`。

- 输入错误返回 400，服务失败返回 502，上传超限返回 413
- 转换后文本超过 600 字符时返回 400，`stage` 为 `tts`，不做截断

### GET /api/audio/<filename>

返回 `data/tts/` 下的音频文件（`audio/wav`）。仅允许白名单扩展名，拒绝路径穿越；文件不存在返回 404。

## 4. 前端如何使用音频

`/api/pipeline` 返回的 `audio_url` 是站内相对地址，可直接用于播放：

```html
<audio id="player" controls></audio>
<script>
  fetch('/api/pipeline', { method: 'POST', body: formData })
    .then(r => r.json())
    .then(data => {
      if (!data.ok) { alert(data.error); return; }
      document.getElementById('player').src = data.audio_url;
    });
</script>
```

同源部署时无需拼接域名；跨域部署需由 Flask 侧配置 CORS（当前未实现）。

## 5. 测试结论

已通过：

- 粤语 TTS、普通话 TTS 均单独真实调用并人工试听通过（音色分别为 Kiki、Serena）
- 浏览器音频播放通过：时长显示正确、进度条可拖动（服务端返回 206）
- 粤语 → 普通话真实全链路通过，人工确认语义一致
- 离线 mock 接口测试 31/31 通过（不产生付费调用）

尚未验证：

- **普通话 → 粤语完整链路尚未验证**（仅分别验证过普通话 ASR 之外的环节）
- `/api/pipeline` 路径、`stage` 字段、错误码约定待团队评审
- 前端真实对接尚未进行

## 6. 团队后续职责

- 已有 Flask 实现（`app.py`）由团队负责审查、按需调整接口命名与错误码
- 前端负责 `templates/`、`static/` 页面与 `audio_url` 播放对接
- `data/tts/` 生成音频的清理策略待团队确定
- 生产部署、鉴权、限流、CORS 等不在当前实现范围内
