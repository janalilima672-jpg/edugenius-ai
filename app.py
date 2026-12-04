from flask import Flask, render_template, request, jsonify, send_from_directory
import json
import urllib.request
import urllib.error
import os

app = Flask(__name__)

def get_key():
    key = os.environ.get("GEMINI_API_KEY")
    if key:
        return key

    path = "/data/data/com.termux/files/home/.config/edugenius/.env"
    try:
        with open(path) as f:
            for line in f:
                if line.startswith("GEMINI_API_KEY="):
                    return line.strip().split("=", 1)[1]
    except FileNotFoundError:
        pass

    return None

def gemini_request(contents, json_mode=False):
    data = {"contents": contents}

    if json_mode:
        data["generationConfig"] = {
            "responseMimeType": "application/json"
        }

    payload = json.dumps(data).encode()
    key = get_key()

    for attempt in range(4):
        req = urllib.request.Request(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent",
            data=payload,
            headers={
                "Content-Type": "application/json",
                "x-goog-api-key": key
            },
            method="POST"
        )

        try:
            with urllib.request.urlopen(req, timeout=90) as res:
                result = json.loads(res.read().decode())
            return result["candidates"][0]["content"]["parts"][0]["text"]
        except urllib.error.HTTPError as e:
            if e.code not in (429, 500, 502, 503, 504) or attempt == 3:
                raise
            import time
            time.sleep(2 ** (attempt + 1))




@app.route("/service-worker.js")
def service_worker():
    response = send_from_directory("static", "service-worker.js")
    response.headers["Service-Worker-Allowed"] = "/"
    response.headers["Cache-Control"] = "no-cache"
    return response

@app.route("/")
def home():
    return render_template("index.html")

@app.route("/ask", methods=["POST"])
def ask():
    body = request.get_json(silent=True) or {}
    question = str(body.get("question", "")).strip()
    history = body.get("history", [])

    if not question:
        return jsonify({"error": "প্রশ্ন লিখুন"}), 400

    instructions = """
You are EduGenius AI, a friendly student teacher.
If asked who created or made EduGenius AI, answer in the student's language. In Bengali, say exactly: "আমাকে সুমন তৈরি করেছে। ❤️"
The creator is Suman. Never claim Suman created ChatGPT.
Answer in exactly the same language used by the student.
Explain clearly and simply. Continue using previous messages as context.
Do not use Markdown bold or italic markers such as ** or *.
Be friendly, accurate and educational.
"""
    creator_keywords = [
        "কে তৈরি করেছে", "কে বানিয়েছে", "কে বানিয়েছে",
        "who created", "who made", "creator"
    ]

    if any(word in question.lower() for word in creator_keywords):
        return jsonify({"answer": "আমাকে সুমন তৈরি করেছে। ❤️"})

    contents = []

    if isinstance(history, list):
        for item in history[-12:]:
            if isinstance(item, dict):
                role = item.get("role")
                msg = str(item.get("text", "")).strip()
                if role in ("user", "model") and msg:
                    contents.append({
                        "role": role,
                        "parts": [{"text": msg[:4000]}]
                    })

    contents.append({
        "role": "user",
        "parts": [{"text": instructions + "\nStudent's question: " + question}]
    })

    try:
        answer = gemini_request(contents)
        return jsonify({"answer": answer})
    except urllib.error.HTTPError as e:
        return jsonify({"error": e.read().decode()[:1000]}), 502
    except Exception as e:
        return jsonify({"error": str(e)}), 500





if __name__ == "__main__":
    app.run(host="0.0.0.0", port=int(os.environ.get("PORT", 5000)))
