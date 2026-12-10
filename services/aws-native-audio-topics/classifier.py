"""Amazon Bedrock Nova Micro: classify meaning of a PT-BR transcript."""
import json
import os
import boto3

bedrock = boto3.client("bedrock-runtime")
ALLOWED_CATEGORIES = {
    "esportes", "tecnologia", "educacao", "ciencia", "culinaria", "entretenimento",
    "jogos", "musica", "animais", "natureza", "saude", "beleza", "moda",
    "viagens", "veiculos", "noticias", "artes", "comercio", "outros"
}

def classify(transcript):
    transcript = " ".join(transcript.split())[:4000]
    if len(transcript.split()) < 5:
        return {"status": "uncertain", "category": "outros", "topics": [], "summary": ""}
    instructions = (
        "Você classifica a temática PRINCIPAL de vídeos do AfiliShop pela transcrição, em português. "
        "Responda SOMENTE JSON válido, objeto com: status ('classified' ou 'uncertain'), "
        "category (uma de: " + ", ".join(sorted(ALLOWED_CATEGORIES)) + "), "
        "topics (lista de 0 a 5 termos específicos em português), summary (frase curta, até 160 caracteres). "
        "Interprete o contexto, não só palavras-chave; distinga negação e assunto incidental. "
        "Não suponha informações não faladas. Se insuficiente/ambíguo, status='uncertain', category='outros', topics=[]. "
        "Isso NÃO é moderação, não classifique idade, violência ou segurança."
    )
    response = bedrock.converse(
        modelId=os.getenv("BEDROCK_MODEL_ID", "amazon.nova-micro-v1:0"),
        system=[{"text": instructions}],
        messages=[{"role": "user", "content": [{"text": "Transcrição:\n" + transcript}]}],
        inferenceConfig={"maxTokens": 220, "temperature": 0},
    )
    answer = "".join(p.get("text", "") for p in response["output"]["message"]["content"])
    answer = answer.strip().removeprefix("```json").removeprefix("```").removesuffix("```").strip()
    data = json.loads(answer)
    if not isinstance(data, dict):
        raise ValueError("Invalid Bedrock response")
    status = data.get("status")
    category = data.get("category")
    topics = data.get("topics")
    summary = data.get("summary")
    if status not in ("classified", "uncertain") or category not in ALLOWED_CATEGORIES or not isinstance(topics, list) or not isinstance(summary, str):
        raise ValueError("Invalid classification schema")
    topics = [str(t).strip()[:60] for t in topics[:5] if isinstance(t, str) and t.strip()]
    if status == "uncertain":
        return {"status": "uncertain", "category": "outros", "topics": [], "summary": ""}
    return {"status": "classified", "category": category, "topics": topics, "summary": summary[:160]}
