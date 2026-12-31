#!/bin/bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
ego="$HOME/.local/bin/ego-browser"
test -x "$ego"
test -f config.json
mode="${1:-run}"
if [[ "$mode" == run && -f idle && $(($(date +%s)-$(stat -f %m idle))) -lt 120 ]]; then exit 0; fi
if ! mkdir busy 2>/dev/null; then
  [[ -s busy/pid ]] || exit 0
  kill -0 "$(cat busy/pid)" 2>/dev/null && exit 0
  rm -f busy/pid
  rmdir busy && mkdir busy || exit 0
fi
echo $$ > busy/pid
trap 'rm -f busy/pid; rmdir busy' EXIT
for ((i=0;i<30;i++)); do
  {
    printf 'const home=%s,probe=%s;\n' "$(python3 -c 'import os,json;print(json.dumps(os.getcwd()))')" "$(if [[ "$mode" == probe ]];then echo true;else echo false;fi)"
    cat worker.js
  } | "$ego" nodejs > last.log 2>&1 || { echo 'Worker interrupted, see private last.log'; exit 1; }
  grep -q SHIJU_DONE last.log || exit 1
  "$ego" nodejs <<'NODE' > finish.log 2>&1
const task=await useTaskSpace("拾句 · 评论同步")
await task.finish({keep:[]})
NODE
  if [[ "$mode" == probe ]]; then grep READ_ONLY last.log; exit; fi
  if grep -q SHIJU_OFF last.log; then touch idle; exit; fi
  grep -q SHIJU_MORE last.log || exit 0
  # Count the time already spent uploading and verifying the receipt.
  python3 -c 'import time,json;time.sleep(max(0,min(15,15+json.load(open("state.json")).get("last",0)/1000-time.time())))'
done
