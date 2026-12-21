#!/usr/bin/env bash
# Downloads the speech test's models (the same files and revisions as ModelCatalog.kt) and
# prints each file's size and SHA-256.
set -euo pipefail
out="$1"
get() {
  local id="$1" base="$2"; shift 2
  mkdir -p "$out/$id"
  for f in "$@"; do
    curl -fsSL --retry 3 -o "$out/$id/$f" "$base$f"
    echo "$id/$f $(stat -c %s "$out/$id/$f") bytes sha256 $(sha256sum "$out/$id/$f" | cut -d' ' -f1)"
  done
}
get moonshine-tiny-en https://huggingface.co/felixem/moonshine-streaming-tiny-optimized/resolve/62de9611040d681e1434acf9d8b8989d88baa2b6/onnx_int8/ \
  encoder_model_int8.onnx decoder_model_int8.onnx decoder_with_past_model_int8.onnx tokenizer.json
get moonshine-small-en https://huggingface.co/Immortalizer/moonshine-streaming-small-onnx/resolve/64ebc81403e04e7810c557615f4119717a6ae88f/ \
  encoder_model_quantized.onnx decoder_model_merged_quantized.onnx tokenizer.json
get indicconformer-te https://huggingface.co/nmukthap/vertexvoice-indic/resolve/10c4d4be11a187fc515840f290b6a11d9d66412f/te/ \
  model.int8.opt.onnx model.int8.opt.onnx.data vocab.txt mel_filters.json hanning_window.json
