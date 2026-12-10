"""Meaning-based PT-BR video topics. No safety/age inference."""
from __future__ import annotations
import os
from functools import lru_cache

TOPICS = {
    "esportes/futebol": "vídeo sobre futebol, partida, jogadores, times, gols, campeonato e treinamento de futebol",
    "esportes/voleibol": "vídeo sobre vôlei, voleibol, quadra, saque, rede, jogadores e competição",
    "esportes/basquete": "vídeo sobre basquete, cesta, quadra, jogadores e competição",
    "tecnologia/robotica": "vídeo sobre robótica, construção de robôs, sensores, automação e máquinas",
    "tecnologia/programacao": "vídeo sobre programação de computadores, código, software e algoritmos",
    "educacao/matematica": "vídeo que ensina matemática, aritmética, álgebra, multiplicação ou geometria",
    "educacao/livros": "vídeo sobre livros, leitura, literatura, resenha literária e biblioteca",
    "educacao/estudos": "vídeo sobre estudo, escola, aula, métodos de aprendizagem e material didático",
    "culinaria/receitas": "vídeo sobre comida, cozinhar, receitas, ingredientes e preparo de pratos",
    "natureza/animais": "vídeo sobre animais, bichos, animais de estimação e vida selvagem",
    "jogos/games": "vídeo sobre jogos eletrônicos, gameplay, videogame e jogadores",
    "musica/instrumentos": "vídeo sobre música, instrumentos musicais, violão, guitarra, canto ou apresentações",
    "ciencia/astronomia": "vídeo sobre astronomia, planetas, estrelas, galáxias e espaço",
    "veiculos/automoveis": "vídeo sobre carros, motores, automóveis, manutenção e trânsito",
    "saude/exercicios": "vídeo sobre exercícios, atividade física, academia e treinamento corporal",
}

@lru_cache(maxsize=1)
def _encoder():
    from sentence_transformers import SentenceTransformer
    return SentenceTransformer(os.getenv("E5_MODEL_PATH", "/opt/models/e5"))

def classify(transcript: str, min_score: float = 0.77, min_gap: float = 0.035, limit: int = 3):
    """Return candidate topics, never assert guaranteed understanding.

    E5 scores are relative; thresholds MUST be calibrated with real PT-BR clips
    before enabling indexing. Empty/uncertain clips yield zero topics.
    """
    text = " ".join(transcript.split())
    if len(text) < 25 or len(text.split()) < 5:
        return {"status": "uncertain", "topics": [], "reason": "insufficient_speech"}
    from sentence_transformers import util
    model = _encoder()
    queries = ["query: " + text[:2000]]
    passages = ["passage: " + desc for desc in TOPICS.values()]
    qe = model.encode(queries, convert_to_tensor=True, normalize_embeddings=True)
    pe = model.encode(passages, convert_to_tensor=True, normalize_embeddings=True)
    scores = util.cos_sim(qe, pe)[0].tolist()
    ordered = sorted(zip(TOPICS.keys(), scores), key=lambda pair: pair[1], reverse=True)
    top = ordered[0][1]
    if top < min_score or (len(ordered) > 1 and top - ordered[1][1] < min_gap):
        return {"status": "uncertain", "topics": [], "reason": "low_semantic_separation",
                "candidates": [{"tag": k, "similarity": round(v, 4)} for k, v in ordered[:3]]}
    selected = [(k, v) for k, v in ordered if v >= min_score and top - v <= 0.09][:limit]
    return {"status": "classified",
            "topics": [{"tag": k, "similarity": round(v, 4)} for k, v in selected]}
