"""乡音无界后端入口：提供语音识别与对话接口。"""

import os

from dotenv import load_dotenv
from flask import Flask, jsonify, request
from werkzeug.exceptions import HTTPException

from services.asr import transcribe
from services.llm import chat

load_dotenv()

app = Flask(__name__)
# 单次上传上限 20MB
app.config["MAX_CONTENT_LENGTH"] = 20 * 1024 * 1024


@app.get("/api/health")
def health():
    return jsonify(
        status="ok",
        llm_model=os.getenv("LLM_MODEL"),
        asr_model=os.getenv("ASR_MODEL"),
    )


@app.post("/api/asr")
def asr():
    audio = request.files.get("audio")
    if audio is None or not audio.filename:
        return jsonify(error="缺少音频文件，请以 multipart/form-data 的 audio 字段上传"), 400

    text = transcribe(audio.read(), audio.filename)
    return jsonify(text=text)


@app.post("/api/chat")
def chat_api():
    payload = request.get_json(silent=True) or {}
    messages = payload.get("messages")
    if not messages and payload.get("text"):
        messages = [{"role": "user", "content": payload["text"]}]
    if not isinstance(messages, list) or not messages:
        return jsonify(error="缺少 messages 或 text 字段"), 400

    return jsonify(reply=chat(messages))


@app.errorhandler(Exception)
def handle_error(err):
    if isinstance(err, HTTPException):
        return jsonify(error=err.description), err.code
    app.logger.exception("请求处理失败")
    return jsonify(error=str(err)), 500


if __name__ == "__main__":
    app.run(host="0.0.0.0", port=int(os.getenv("PORT", "5000")), debug=True)
