FROM public.ecr.aws/lambda/python:3.12

# Build-time downloads only. Runtime requires no HF access.
RUN dnf install -y ffmpeg-free unzip && dnf clean all
COPY requirements.txt /tmp/requirements.txt
RUN pip install --no-cache-dir -r /tmp/requirements.txt
RUN mkdir -p /opt/models && \
    python -c "import urllib.request; urllib.request.urlretrieve('https://alphacephei.com/vosk/models/vosk-model-small-pt-0.3.zip','/tmp/vosk.zip')" && \
    python -m zipfile -e /tmp/vosk.zip /opt/models && \
    mv /opt/models/vosk-model-small-pt-0.3 /opt/models/vosk && \
    python -c "from sentence_transformers import SentenceTransformer; SentenceTransformer('intfloat/multilingual-e5-small').save('/opt/models/e5')"
COPY handler.py topics.py ${LAMBDA_TASK_ROOT}/
CMD ["handler.lambda_handler"]
