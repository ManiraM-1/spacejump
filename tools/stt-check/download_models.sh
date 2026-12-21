#!/usr/bin/env bash
# Downloads the speech test's models (the same files and revisions as ModelCatalog.kt) and
# prints each file's size and SHA-256.
set -euo pipefail
out="$1"
get() {
  local id="$1" base="$2"; shift 2
  mkdir -p "$out/$id"
  for f in "$@"; do
    local name="${f##*/}"
    curl -fsSL --retry 3 -o "$out/$id/$name" "$base$f"
    echo "$id/$name $(stat -c %s "$out/$id/$name") bytes sha256 $(sha256sum "$out/$id/$name" | cut -d' ' -f1)"
  done
}
get moonshine-tiny-en https://huggingface.co/onnx-community/moonshine-tiny-ONNX/resolve/a6da1241cd305dcd64eab1edbd615f2bb9aabb95/ \
  onnx/encoder_model_quantized.onnx onnx/decoder_model_merged_quantized.onnx tokenizer.json
get moonshine-base-en https://huggingface.co/onnx-community/moonshine-base-ONNX/resolve/02858c8ea265e086aeb6d20413c223dfd9206bec/ \
  onnx/encoder_model_quantized.onnx onnx/decoder_model_merged_quantized.onnx tokenizer.json
get moonshine-small-en https://huggingface.co/Immortalizer/moonshine-streaming-small-onnx/resolve/64ebc81403e04e7810c557615f4119717a6ae88f/ \
  encoder_model_quantized.onnx decoder_model_merged_quantized.onnx tokenizer.json
get indicconformer-te https://huggingface.co/nmukthap/vertexvoice-indic/resolve/10c4d4be11a187fc515840f290b6a11d9d66412f/te/ \
  model.int8.opt.onnx model.int8.opt.onnx.data vocab.txt mel_filters.json hanning_window.json
get silero-vad https://raw.githubusercontent.com/snakers4/silero-vad/446da2ad95fc90d67a3b12e12ea3f5410b9b3ec4/src/silero_vad/data/ \
  silero_vad.onnx
