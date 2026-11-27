# Spring versijų API

Java 21 ir Maven aplikacija, perkelianti `run-version.sh` logiką į HTTP endpointą.
Naudojama Spring Boot 4.0.5, paliekant projekte buvusią versiją.

## Paleidimas

Reikia Java 21, Maven, Docker su Compose ir veikiančio Docker daemon.
Projekto `.env` faile nustatyk `OPENAI_API_KEY` (rakto nekelk į Git).

```sh
docker compose build
mvn spring-boot:run
```

Arba `mvn package` ir `java -jar target/rootdock-agent-1.0.0.jar`.

## Nauja versija

```sh
curl --fail-with-body http://localhost:8080/api/versions \
  -H 'Content-Type: application/json' \
  -d '{"userId":"user2","prompt":"Pakeisk puslapio dizainą į melsvą"}'
```

Sėkmės atsakymas: HTTP 201.

```json
{
  "userId": "user2",
  "version": "v003",
  "workspace": "/absoliutus/kelias/workspace/user2/v003",
  "status": "DONE"
}
```

Versija priklauso nuo esamų katalogų: naujam vartotojui sukuriama `v001`,
kitu atveju ankstesnė versija rekursyviai kopijuojama į kitą katalogą.
Numeracija tęsiama ir po `v999`. Pirma versija tuščia, kaip ir skripte;
šablonas automatiškai nekopijuojamas.

Vykdoma `docker compose run --rm -T codex <prompt>` su `WORKSPACE_PATH`,
nurodančiu naują katalogą. Promptas perduodamas kaip atskiras proceso argumentas.
Standartinė įvestis uždaroma, išvestis rodoma aplikacijos žurnale.
Užklausa sinchroninė ir baigiasi tik pasibaigus procesui.

`userId`: 1–64 lotyniškos raidės, skaičiai, `_` arba `-`, pirmas simbolis raidė
ar skaičius. `prompt`: netuščias, iki 32000 simbolių, be NUL.

Klaidos grąžinamos `application/problem+json`: 400 netinkama įvestis,
409 tuo metu kuriama versija, 502 Docker/Codex klaida, 504 viršyta laiko riba,
503 nutrauktas vykdymas, 500 katalogų paruošimo klaida.
Po nesėkmės katalogas paliekamas, kaip skripte; atsakyme pateikiama versija ir
katalogas, jei jie jau buvo parinkti. Kita užklausa kuria kitą versiją.

## Konfigūracija

| Aplinkos kintamasis | Numatytoji reikšmė | Paskirtis |
| --- | --- | --- |
| `SERVER_ADDRESS` | `127.0.0.1` | HTTP adresas |
| `SERVER_PORT` | `8080` | HTTP portas |
| `RUNNER_PROJECT_DIRECTORY` | `.` | Katalogas su `compose.yaml` ir `.env` |
| `RUNNER_WORKSPACE_DIRECTORY` | `workspace` | Darbo katalogas, santykinis projekto katalogui arba absoliutus |
| `RUNNER_DOCKER_EXECUTABLE` | `docker` | Docker vykdomasis failas |
| `RUNNER_TIMEOUT` | `30m` | Maksimali proceso vykdymo trukmė |

Aplikaciją paleisk projekto kataloge arba nustatyk `RUNNER_PROJECT_DIRECTORY`.
Versijų kūrimo užraktai galioja vienai JVM; tą patį workspace naudok su vienu
aplikacijos egzemplioriumi ir tuo metu nepaleisk `run-version.sh`.
Pasibaigus laikui stabdomas vietinis Compose procesas; Docker konteinerio
sustabdymas nėra garantuojamas. Prireikus patikrink `docker ps`.
API neturi autentifikacijos ir pagal nutylėjimą klausosi tik localhost.

## Testai

```sh
mvn test
```

Testai naudoja laikinus katalogus ir Docker pakaitalą: tikrina numeraciją,
kopijavimą, argumentus, uždarą stdin, nesėkmes, laiko ribą ir kelių validaciją.

---

# Codex Docker Example

Paprastas Codex CLI paleidimas Docker konteineryje.

## 1. Paruošk .env

Nukopijuok:

    cp .env.example .env

Tada į `.env` įrašyk savo OpenAI API raktą.

## 2. Sukurk image

    docker compose build

## 3. Paleisk Codex

    docker compose run --rm codex

`workspace/` katalogas yra prijungtas prie konteinerio kaip `/workspace`,
todėl Codex atlikti failų pakeitimai išliks kompiuteryje.

## Paprastas testas

Codex lange pabandyk:

    Open test.js and change it so it prints the current date after the greeting.

Tada patikrink:

    cat workspace/test.js
    
    Tiesiog
docker compose run --rm --build codex
    
    Run without interaction
    
docker compose run --rm -T codex codex exec "Sukurk failą hello.txt su tekstu Hello World"



docker compose run --rm -T codex \
  codex exec \
  --skip-git-repo-check \
  --dangerously-bypass-approvals-and-sandbox \
  "Sukurk failą hello.txt su tekstu Hello World" \
  < /dev/null
  
  
  docker compose run --rm -T codex \
  "Sukurk failą hello.txt su tekstu Hello World" \
  < /dev/null
  
  docker compose run --rm -T codex \
  "Atidaryk ir pamodifikuok psulapio logo kagd butu GESUNDIS logotipas" \
  < /dev/null
  
  
  
  
  WORKSPACE_PATH=./workspaces/user1 \
docker compose run --rm -T codex \
  "sukurk failiuka helooworld.txt" \
  < /dev/null
  
  
  
//----------works--------  
  WORKSPACE_PATH=./workspace/user1 \
docker compose run --rm -T codex \
  "pakeisk puslpio dizaine i melsva" \
  < /dev/null
  
//----------------------------  
set -a
source .env
set +a

mkdir -p ./workspaces/user1/public/images

curl -sS https://api.openai.com/v1/images/generations \
  -H "Authorization: Bearer $OPENAI_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "gpt-image-2.5-flare",
    "prompt": "Modern premium car service workshop, cinematic lighting, wide website hero image, no text",
    "size": "1536x1024",
    "output_format": "webp"
  }' \
| jq -r '.data[0].b64_json' \
| base64 --decode > ./workspace/user1/public/images/hero.webp
