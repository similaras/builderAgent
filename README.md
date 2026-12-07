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

### Java API paleidimas konteineryje

Kiekvienam agento konteineriui skiriama iki 0,5 CPU, 512 MB atminties ir
128 procesų / gijų. Atminties ir swap bendra riba yra 512 MB. Ribos
nustatomos Compose faile.

Tai yra vieno agento, o ne visų agentų bendra riba. Pakeistos reikšmės
taikomos naujai paleidžiamiems konteineriams. Ribų taikymas priklauso nuo
Docker serverio konfigūracijos.


API veikia naudotoju `appuser` (numatytasis UID ir GID – `1001`), sistemos ir
Java laiko zona – UTC. Naudotojui reikia rašymo teisių į projekto darbo
katalogą ir prieigos prie Docker lizdo. Jei reikia, `.env` faile nustatyk
`DOCKER_GID` pagal Docker lizdo grupės skaitinį ID (numatytoji reikšmė `0`).

Iš projekto katalogo, užpildžius `.env` duomenų bazės prisijungimo duomenis:

```sh
mvn package -DskipTests
docker compose build codex
docker compose up -d --build
docker compose logs -f api
```

API pasiekiama adresu `http://localhost:8080`. Jei portas užimtas, `.env`
faile nustatyk, pavyzdžiui, `API_PORT=8081`. Sustabdyti galima komanda
`docker compose down`. `codex` tarnyba paleidžiama atskirai kiekvienai API
užklausai; jos nereikia nuolat laikyti veikiančios.
Pakeitus Java kodą, prieš kuriant API atvaizdą reikia iš naujo įvykdyti
`mvn package -DskipTests`, kad `target/` kataloge esantis JAR būtų atnaujintas.

API konteineriui prijungiamas Docker lizdas ir projekto katalogas tuo pačiu
absoliučiu keliu, kad jis galėtų paleisti Codex konteinerius su tinkamais
darbo katalogais. Prieiga prie Docker lizdo suteikia konteineriui plačias
teises Docker aplinkoje. Konteineryje duomenų bazė pasiekiama per
`host.docker.internal:5432`; kitą adresą galima nustatyti per
`DB_URL_CONTAINER` faile `.env`.

Produkcijai naudok `compose-prod.yaml`. Jis paleidžia API iš jau sukurto
`rootdock-builder-api:1.0.2` image ir nesukuria duomenų bazės konteinerio.
Image turi būti prieinamas serveryje; išorinės duomenų bazės adresą ir
prisijungimo duomenis nustatyk `.env` faile. PHP ir Codex image kuriami
serveryje iš atitinkamų Dockerfile:

Produkcinis Nginx naudoja `nginx/nginx-prod.conf` ir HTTPS prievadą 443
(`HTTPS_PORT` leidžia pakeisti išorinį prievadą). Prieš paleidžiant įdėk
sertifikatų grandinę `nginx/certs/fullchain.pem` ir privatų raktą
`nginx/certs/privkey.pem`.
Sertifikatas turi atitikti naudojamus domenus. Esama peržiūrų konfigūracija
vis dar naudoja `*.preview.localhost`; produkcinis domenas turi būti suderintas
su Nginx, PHP ir ekrano nuotraukų adresais.

```sh
docker compose -f compose-prod.yaml --profile agent build codex
docker compose -f compose-prod.yaml up -d
docker compose -f compose-prod.yaml ps
```

Produkcinis API naudoja `/srv/rootdock/workspace` ir skaito instrukcijas iš
`/srv/rootdock/agent-instructions.md`. Sukurk šiuos kelius prieš paleisdamas
Compose; API naudotojui UID 1001 reikia skaityti instrukcijas ir rašyti į
`workspace`, o PHP turi turėti skaitymo prieigą prie projekto failų.
`compose-codex.yaml` prijungiamas į API konteinerį ir naudojamas tik laikiniems
Codex konteineriams. `OPENAI_API_KEY` nustatomas `.env` faile.

### PostgreSQL

Aplikacija jungiasi prie jau veikiančio kito projekto PostgreSQL konteinerio
per jo į kompiuterį iškeltą 5432 portą. Naujas duomenų bazės konteineris
šiame projekte nekuriamas. Prieš paleisdamas aplikaciją nustatyk prisijungimo
duomenis projekto `.env` faile (naudok kito projekto PostgreSQL naudotoją ir
slaptažodį):

```sh
DB_URL=jdbc:postgresql://localhost:5432/builder?currentSchema=core
DB_USERNAME=naudotojas
DB_PASSWORD=slaptazodis
```

Spring aplikacija paleidžiant iš projekto katalogo automatiškai nuskaito `.env`:

```sh
mvn spring-boot:run
```

Numatytasis adresas yra `jdbc:postgresql://localhost:5432/builder?currentSchema=core`.
Jei duomenų bazės pavadinimas arba portas kitoks, nustatyk `DB_URL`.
DAO užklausoms numatytoji schema nustatyta per `spring.datasource.hikari.schema=core`.
Jei Spring aplikacija paleidžiama konteineryje, `localhost` reiškia patį
konteinerį: nustatyk pasiekiamą PostgreSQL adresą ir, naudojant konteinerio
vardą `postgres`, prijunk abu konteinerius prie to paties Docker tinklo.
Prisijungimo naudotojai ir reikalingos teisės turi būti paruošti esamoje bazėje.

### Liquibase migracijos

Paleidžiant API, Liquibase automatiškai vykdo XML migracijas iš
`src/main/resources/db/changelog/db.changelog-master.xml` su atskiru
prisijungimu, kurį reikia įrašyti į `.env`:

```env
LIQUIBASE_DB_USERNAME=builder_migrator
LIQUIBASE_DB_PASSWORD=slaptazodis
```

Liquibase naudoja tą patį bazės adresą kaip aplikacija: `DB_URL`, o
konteineryje – `DB_URL_CONTAINER`.

PostgreSQL administratorius turi iš anksto sukurti naudotojus ir `core` schemą
bei suteikti reikalingas teises. Liquibase istorijos ir užrakto lentelės
saugomos schemoje `core`, todėl ji turi egzistuoti prieš paleidimą. Po pirmojo
migracijų paleidimo aplikacijos naudotojui reikia suteikti `SELECT`, `INSERT`,
`UPDATE` teises į `core.builder_jobs` suteikia Liquibase migracija
`changes/perm/002-jobs-perm.xml` naudotojui, nurodytam per `DB_USERNAME`.
Šis naudotojas turi egzistuoti prieš paleidžiant migraciją;
Liquibase naudotojas turi turėti teisę suteikti šias teises.
Jei bazė nepasiekiama ar migracija nepavyksta, aplikacija nepasileis.

Pirmoji migracija sukuria `core.builder_users` lentelę su tekstiniu `id`
ir sukūrimo laiku `created_at`. Tai tik pradinė lentelė: dabartinis API
vartotojų į ją dar neįrašo ir autentifikacijos ji nesuteikia.
Naujoms lentelėms pridėk naują XML failą `db/changelog/changes/` kataloge
ir įtrauk jį į pagrindinį changelog. Jau įvykdytų changeset nekeisk.

## Vietinė PHP peržiūra

Paleisk peržiūros konteinerius:

```sh
docker compose up -d preview-nginx
```

Atidaryk `http://user1.preview.localhost:9090/`. PHP konteineryje veikiantis
Apache skaito projektų `.htaccess` taisykles. Po sėkmingo darbo `latest`
nuoroda atnaujinama į naują versiją; nepavykusio darbo versija nerodoma.
Iki šios funkcijos sukurtoms versijoms nuorodą galima sukurti rankiniu būdu,
pavyzdžiui, `ln -s v7 workspace/user1/latest`. Subdomene palaikomos mažosios
raidės, skaičiai ir brūkšneliai. Jei naršyklė neranda `*.localhost`, patikrink su
`curl --resolve user1.preview.localhost:9090:127.0.0.1 http://user1.preview.localhost:9090/`.

API pasiekiamas per `http://localhost:9090/api/v1/`, o Java aplikacija tiesiogiai
per `http://localhost:8080/api/v1/`. Peržiūros prievadą keičia `PREVIEW_PORT`.

Peržiūra skirta vietiniam testavimui: PHP procesas gali skaityti visą `workspace`,
todėl joje nevykdyk nepatikimų projektų. Konteineriai apriboti tik skaitymu,
o prievadas pasiekiamas tik per localhost.

## Nauja versija

API užklausoms reikia RootDock `CUSTOMER` prieigos JWT. Į `.env` įrašyk tuos
pačius customer access rakto nustatymus kaip RootDock aplikacijoje:

```properties
SECURITY_JWT_CUSTOMER_ACCESS_CURRENT_KID=c1
SECURITY_JWT_CUSTOMER_ACCESS_KEYS_c1=<base64-koduotas-raktas>
```

Raktas turi būti bent 256 bitų. Prieš paleidžiant API jis privalo būti
nustatytas; pavyzdžiuose `CUSTOMER_TOKEN` yra RootDock išduotas JWT, o `userId`
gaunamas iš tokeno `sub` (customer UUID). Galiojančio tokeno `accountId`
prieinamas per `AccountRequestScope`, o `userId` – per `UserRequestScope`.

Pirmai versijai sukurti nukopijuok šabloną iš `workspace/projects/{cloneFrom}`:

```sh
curl --fail-with-body http://localhost:8080/api/v1/versions/initiate \
  -H "Authorization: Bearer $CUSTOMER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"projectSlug":"mano-projektas","projectName":"Mano projektas","cloneFrom":"project1"}'
```

Sukuriamas `workspace/{projectSlug}/v1`, grąžinamas HTTP 201 su `userId`, `projectName`, `cloneFrom` ir
`version`. Jei slug jau naudojamas, grąžinamas HTTP 409; jei šablono nėra,
HTTP 404. Vartotojo vardas `projects` rezervuotas šablonų katalogui.

```sh
curl --fail-with-body http://localhost:8080/api/v1/versions/create \
  -H "Authorization: Bearer $CUSTOMER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"projectSlug":"mano-projektas","prompt":"Pakeisk puslapio dizainą į melsvą"}'
```

Užklausa įrašoma į PostgreSQL eilę. Atsakymas: HTTP 202, `Location` antraštėje
pateikiamas darbo būsenos adresas.

```json
{
  "id": "f2decb1e-3f25-4b52-a335-7f2fbc1b15aa",
  "userId": "11111111-1111-4111-8111-111111111111",
  "status": "QUEUED"
}
```

Būseną tikrink su `GET /api/v1/jobs/{id}`. Būsenos: `QUEUED`, `RUNNING`, `DONE`,
`FAILED`; baigtame darbe pateikiama versija, katalogas ir agento atsakymas
`result` lauke arba klaidos pranešimas. Agentų atsakymai ribojami iki 1 MiB;
viršijus šią ribą darbas pažymimas nepavykusiu.
Tam pačiam projektui vienu metu vykdomas vienas darbas; skirtingų projektų darbai gali vykti lygiagrečiai. Vienu metu vykdomų darbų
skaičius nustatomas Compose failo `RUNNER_MAX_CONCURRENT_JOBS` reikšme (`3`),
eilės tikrinimo intervalas – `RUNNER_JOB_POLL_INTERVAL` (numatytoji `2s`).
Periodinis `BuilderJob` patikrina eilę ir paleidžia darbus, kai yra laisvų vietų.
Eilė yra PostgreSQL ir išlieka perkrovus API. Perkrovus API, nutrūkę `RUNNING`
darbai pažymimi `FAILED` po jų konteinerių pašalinimo; jie automatiškai
nekartojami. Vienai bazei ir darbo katalogui paleisk tik vieną API egzempliorių.
Eilė neturi maksimalaus dydžio: būtina riboti užklausų dažnį prieš leidžiant ja
naudotis iš išorės. Projektai priklauso customer UUID, o katalogai atskiriami pagal `projectSlug`. PHP peržiūrai JWT autentifikacija netaikoma.

Versija priklauso nuo esamų projekto katalogų: naujam projektui sukuriama `v1`,
kitu atveju ankstesnė versija rekursyviai kopijuojama į kitą katalogą.
Pasirinktinai užklausoje pateik `"fromVersion":"v1"`, jei naują versiją reikia
kopijuoti iš konkrečios to paties projekto versijos. Naujos versijos numeris
vis tiek nustatomas pagal didžiausią esamą numerį. Nepateikus lauko arba nurodžius
`null`, kopijuojama naujausia versija. Jei nurodyta versija neegzistuoja,
darbas pažymimas `FAILED`, kai jį paima vykdytojas.
Parinkta pradinė versija įrašoma į darbo `fromVersion` lauką; kuriant pirmąją
versiją jis lieka `null`, nes ankstesnės versijos nėra.
Esami katalogai su nuliais (pvz., `v001` ar `v0001`) ir toliau atpažįstami.
Numeracija tęsiama ir po `v9999`. Pirma versija tuščia, kaip ir skripte;
šablonas automatiškai nekopijuojamas.

Vykdoma `docker compose run --rm -T codex <prompt>` su `WORKSPACE_PATH`,
nurodančiu naują katalogą. Promptas perduodamas kaip atskiras proceso argumentas.
Agento konteineryje yra PHP CLI, todėl jis gali tikrinti PHP sintaksę ir paleisti
vietinį PHP serverį šablonams patikrinti. Pakeitus Dockerfile, agento atvaizdą
atnaujink komanda `docker compose --profile agent build codex`.
Standartinė įvestis uždaroma, galutinis atsakymas išsaugomas duomenų bazėje,
o vykdymo pranešimai rodomi aplikacijos žurnale.
Užklausa baigiasi įrašius darbą į eilę; agentas paleidžiamas fone.

`userId`: 1–64 lotyniškos raidės, skaičiai, `_` arba `-`, pirmas simbolis raidė
ar skaičius. `prompt`: netuščias, iki 32000 simbolių, be NUL.

Klaidos grąžinamos `application/json`: 400 netinkama įvestis,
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
API naudoja customer JWT autentifikaciją ir pagal nutylėjimą klausosi tik localhost.

### Agento instrukcijos

Failą `agent-instructions.md` projekto kataloge galima redaguoti: jo turinys
perskaitomas ir pridedamas prieš vartotojo užduotį kiekvieną kartą paleidžiant
agentą. Išsaugoti pakeitimai taikomi kitai užduočiai, nereikia perkurti JAR
ar konteinerio. Failas turi būti pasiekiamas API procesui, netuščias ir ne
didesnis kaip 32 KiB; priešingu atveju užduotis nevykdoma.

Šios instrukcijos yra papildomos taisyklės modeliui; jos nepakeičia Docker
izoliacijos, tinklo, failų teisių ir prisijungimo duomenų apsaugos.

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
  --sandbox workspace-write \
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

Projektai identifikuojami unikaliu `projectSlug`: mažosios lotyniškos raidės, skaitmenys ir vidiniai brūkšneliai, iki 63 simbolių; pradžioje ir pabaigoje turi būti raidė arba skaitmuo. Jis naudojamas peržiūros adrese
`http://{projectSlug}.preview.localhost:9090/` ir kataloge `workspace/{projectSlug}`.
Tas pats `userId` gali turėti kelis projektus. Inicijuojant ir redaguojant projektą `userId` gaunamas iš JWT. Redaguoti galima tik tam naudotojui priklausantį projektą.

Abiejose užklausose būtinas `projectSlug`; `userId` nurodyti nereikia:

```json
{"projectSlug":"mano-projektas","projectName":"Mano projektas","cloneFrom":"project1"}
```

```json
{"projectSlug":"mano-projektas","prompt":"Pakeisk dizainą"}
```

Esami projektų katalogai automatiškai nepriskiriami savininkams: prieš juos
naudojant reikia patikimai nustatyti savininką ir įrašyti `project_slug` bei
`user_id` į `core.builder_projects`. Seni eilėje esantys darbai be slug bus
pažymėti kaip nesėkmingi ir turės būti pateikti iš naujo.

`projectName` yra privalomas projekto pavadinimas (iki 255 simbolių). Esamiems projektams migracija pradiniu pavadinimu nustato jų `projectSlug`.

Prisijungusio naudotojo projektus grąžina `GET /api/v1/versions/projects` su JWT. Atsakymas yra sąrašas objektų su `projectSlug` ir `projectName`, surikiuotas pagal sukūrimo laiką nuo naujausių; jei projektų nėra, grąžinamas tuščias sąrašas.

`GET /api/v1/versions/history/mano-projektas` grąžina prisijungusiam naudotojui priklausančio projekto versijų katalogų pavadinimus mažėjančia numerio tvarka, pavyzdžiui `["v3","v2","v1"]`. Sąraše yra ir nepavykusių darbų palikti versijų katalogai.

`GET /api/v1/jobs/history/{projectSlug}` grąžina prisijungusiam naudotojui priklausančio projekto darbus, pradedant naujausiu pagal `createdAt`. Jei darbų nėra, grąžinamas tuščias sąrašas.

Prisijungusio naudotojo tokenų balansui (naudotojas nustatomas pagal JWT):

- `POST /api/v1/users/token-balance` sukuria balansą su 5000 tokenų.
- `GET /api/v1/users/token-balance` grąžina balansą.
- `POST /api/v1/users/token-balance/deduct` su JSON `{"amount":100}` atima teigiamą tokenų kiekį.

Pakartotinai sukurti balanso negalima (409). Nepakankamas balansas taip pat grąžina 409, o nerastas balansas – 404.

Tokenų nustatymai: `TOKEN_DEFAULT_BALANCE` (numatytasis `5000`) ir `TOKEN_JOB_COST` (numatytasis `1000`). Keičiant pradinį balansą, jis taikomas tik naujai kuriamiems įrašams.

`DELETE /api/v1/versions/projects/{projectSlug}` pašalina prisijungusiam naudotojui priklausantį projektą, jo darbus, o workspace katalogą perkelia į `workspace/deleted/` su unikaliu vardu. Jei projektas turi laukiančių ar vykdomų darbų, grąžinamas 409.

Baigus versijos generavimą ar atkūrimą, Gotenberg sukuria `workspace/{projectSlug}/{version}/screenshot/preview.png`. `SCREENSHOT_GOTENBERG_URL` nustato Gotenberg adresą API procesui, o `SCREENSHOT_PREVIEW_URL_TEMPLATE` – puslapio URL šabloną (`%s` pakeičiamas projekto slug). Jei screenshot nepavyksta, darbas pažymimas `FAILED`.

Gotenberg žurnalas rašomas į `gotenberg/logs/gotenberg.log` ir išlieka matomas per `docker logs rootdock-screenshot`. Katalogas turi būti rašomas konteinerio naudotojui (oficialaus atvaizdo UID/GID 1001).

`preview-php` Apache access ir error žurnalai rašomi į `php/logs/access.log` ir `php/logs/error.log`; juos taip pat galima peržiūrėti per `docker compose logs preview-php`.

`preview-nginx` access ir error žurnalai rašomi į `nginx/logs/access.log` ir `nginx/logs/error.log`; juos taip pat galima peržiūrėti per `docker compose logs preview-nginx`.
