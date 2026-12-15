#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
id="kr4-check-$(openssl rand -hex 6)"
docker image inspect exam-center-web:3.0.0 >/dev/null || {
  echo "Сначала соберите сервер командой bash scripts/kr3-start.sh из корня проекта."
  exit 1
}
docker network create "$id" >/dev/null
cleanup() {
  docker rm -f "$id-api" "$id-db" >/dev/null 2>&1 || true
  docker network rm "$id" >/dev/null 2>&1 || true
}
trap cleanup EXIT
export POSTGRES_PASSWORD="$(openssl rand -hex 20)"
export SPRING_DATASOURCE_PASSWORD="$POSTGRES_PASSWORD"
export JWT_SECRET_BASE64="$(openssl rand -base64 48)"
export BOOTSTRAP_ADMIN_PASSWORD="Tmp1!$(openssl rand -hex 12)"
export BOOTSTRAP_ADMIN_EMAIL=android-check@example.org
docker run --rm -d --name "$id-db" --network "$id" --tmpfs /var/lib/postgresql/data \
  -e POSTGRES_PASSWORD -e POSTGRES_DB=exam_mobile_test postgres:17-alpine >/dev/null
docker run --rm -d --name "$id-api" --network "$id" -p 127.0.0.1::8080 \
  -e SPRING_DATASOURCE_URL="jdbc:postgresql://$id-db:5432/exam_mobile_test" \
  -e SPRING_DATASOURCE_USERNAME=postgres -e SPRING_DATASOURCE_PASSWORD -e JWT_SECRET_BASE64 \
  -e BOOTSTRAP_ADMIN_EMAIL -e BOOTSTRAP_ADMIN_PASSWORD -e PERMANENT_DELETE_ENABLED=true \
  -e TZ=Europe/Moscow exam-center-web:3.0.0 >/dev/null
url="http://$(docker port "$id-api" 8080/tcp)"
for i in {1..60}; do
  if curl --silent --fail "$url/actuator/health" >/dev/null; then break; fi
  sleep 1
done
curl --fail --silent --show-error "$url/actuator/health"
export KR4_TEST_URL="$url/api/"
unset POSTGRES_PASSWORD SPRING_DATASOURCE_PASSWORD JWT_SECRET_BASE64
./gradlew -Pkr4ContractTest testDebugUnitTest --tests '*BackendContractTest'
