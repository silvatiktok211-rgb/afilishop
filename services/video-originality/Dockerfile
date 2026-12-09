FROM python:3.11-slim-bookworm AS build
ARG META_REV=6f969578753cb3b772f2cf0005584d7c90beac16
RUN apt-get update && apt-get install -y --no-install-recommends git make g++ cmake pkg-config ffmpeg libavdevice-dev libavfilter-dev libavformat-dev libavcodec-dev libswresample-dev libswscale-dev libavutil-dev && rm -rf /var/lib/apt/lists/*
RUN git clone --no-checkout https://github.com/meta/ThreatExchange.git /src/meta && git -C /src/meta checkout --detach "$META_REV" && test "$(git -C /src/meta rev-parse HEAD)" = "$META_REV" && make -C /src/meta/tmk/cpp -j1 tmk-hash-video tmk-two-level-score
COPY requirements.txt /src/requirements.txt
RUN python -m venv /opt/venv && CMAKE_BUILD_PARALLEL_LEVEL=1 /opt/venv/bin/pip install --no-cache-dir -r /src/requirements.txt
FROM python:3.11-slim-bookworm
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg libstdc++6 && rm -rf /var/lib/apt/lists/*
COPY --from=build /opt/venv /opt/venv
COPY --from=build /src/meta/tmk/cpp/tmk-hash-video /src/meta/tmk/cpp/tmk-two-level-score /opt/tmk/
COPY --from=build /src/meta/LICENSE /opt/licenses/Meta-ThreatExchange-LICENSE
COPY originality.py test_originality.py /app/
WORKDIR /app
ENV PATH="/opt/venv/bin:$PATH" PYTHONDONTWRITEBYTECODE=1 OMP_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1
RUN python -m unittest -v test_originality && python -c 'import vpdq'
USER 65532:65532
ENTRYPOINT ["python","/app/originality.py","--tmk-bin","/opt/tmk"]
