#!/usr/bin/env bash
#
# 커밋 전 금지 패턴 스캔.
#
# 사람의 기억에 맡기면 언젠가 샌다. 공개 전 마지막 관문은 기계여야 한다.
#
#   bash scripts/check-forbidden.sh            # 추적 중인 파일 전체
#   bash scripts/check-forbidden.sh --staged   # 스테이징된 파일만 (pre-commit 용)
#
# 사내 고유명사 목록은 그 자체가 민감하므로 저장소에 두지 않는다.
# 저장소 루트에 .forbidden.local 을 만들어 한 줄에 정규식 하나씩 적는다 (gitignore 됨).
#
set -uo pipefail

cd "$(dirname "$0")/.." || exit 2
ROOT="$PWD"
LOCAL_LIST="$ROOT/.forbidden.local"

# 어느 저장소에나 해당하는 일반 패턴. 고유명사는 .forbidden.local 로 분리한다.
GENERIC_PATTERNS=(
  'jdbc:[a-z0-9]+://[^ "'"'"']+'                    # 실제 접속 문자열
  '\b(10(\.[0-9]{1,3}){3}|172\.(1[6-9]|2[0-9]|3[01])(\.[0-9]{1,3}){2}|192\.168(\.[0-9]{1,3}){2})\b'  # 사설 IP
  '-----BEGIN [A-Z ]*PRIVATE KEY-----'              # 개인키
  '\bAKIA[0-9A-Z]{16}\b'                            # AWS 액세스 키
  '(password|passwd|pwd|secret|token|api[_-]?key)\s*[:=]\s*["'"'"'][^"'"'"']{4,}'  # 평문 비밀번호
  '[A-Za-z0-9._%+-]+@(?!example\.(com|org))[A-Za-z0-9.-]+\.(co\.kr|kr|com)'        # 실제 이메일
)

TARGETS=()
if [[ "${1:-}" == "--staged" ]]; then
  mapfile -t TARGETS < <(git diff --cached --name-only --diff-filter=ACM)
else
  mapfile -t TARGETS < <(git ls-files)
fi

# 스캔 대상에서 제외: 바이너리와 자기 자신(패턴 정의가 들어 있다)
FILTERED=()
for f in "${TARGETS[@]}"; do
  [[ -f "$f" ]] || continue
  [[ "$f" == "scripts/check-forbidden.sh" ]] && continue
  grep -Iq . "$f" 2>/dev/null || continue   # 바이너리 건너뛰기
  FILTERED+=("$f")
done

if [[ ${#FILTERED[@]} -eq 0 ]]; then
  echo "검사할 파일이 없다."
  exit 0
fi

hits=0

scan() {
  local pattern="$1" label="$2"
  local out
  out=$(grep -nPI --color=never -e "$pattern" "${FILTERED[@]}" 2>/dev/null)
  if [[ -n "$out" ]]; then
    echo "[$label] $pattern"
    sed 's/^/    /' <<< "$out"
    hits=$((hits + 1))
  fi
}

for p in "${GENERIC_PATTERNS[@]}"; do
  scan "$p" "일반"
done

if [[ -f "$LOCAL_LIST" ]]; then
  while IFS= read -r line; do
    [[ -z "$line" || "$line" == \#* ]] && continue
    scan "$line" "고유명사"
  done < "$LOCAL_LIST"
else
  echo "경고: $LOCAL_LIST 가 없다. 사내 고유명사 검사는 건너뛴다." >&2
  echo "       한 줄에 정규식 하나씩 적어 두면 함께 검사한다 (대소문자 구분)." >&2
fi

echo
if [[ $hits -gt 0 ]]; then
  echo "금지 패턴 $hits 종류가 걸렸다. 커밋하지 말 것."
  exit 1
fi

echo "통과 — 검사한 파일 ${#FILTERED[@]}개."
