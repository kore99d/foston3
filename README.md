# Oficina Patinete Tool

App Android (Kotlin + Compose) para conectar, ler telemetria e ajustar
parâmetros (velocidade, corrente/amperagem, trava de roda) de
controladoras/displays de patinete, moto elétrica ou placa própria via
Bluetooth Low Energy — com uma bancada de ensaios pensada para quem
fabrica e precisa descobrir os limites seguros de cada placa.

## As três abas do app

- **Controle**: liga num perfil já conhecido e ajusta velocidade,
  corrente e trava de roda com sliders.
- **Explorador BLE**: conecta em QUALQUER display/controladora, lista
  todos os serviços/características BLE, deixa enviar hex manual e ver
  respostas ao vivo. É aqui que se descobre o protocolo de uma marca ou
  placa nova, e se salva como perfil reutilizável.
- **Bancada**: pensada para teste em laboratório — rampa gradual de
  corrente, corte automático por sobrecorrente/sobretemperatura,
  confirmação de imobilidade obrigatória antes de liberar ensaio, parada
  de emergência, gráfico ao vivo, identificação de firmware, backup de
  parâmetros e exportação do ensaio (CSV/relatório).

## O que funciona de verdade, sem gambiarra

- **Transporte genérico FFE0/FFE1** (HM-10, AT-09, JDY-08/23/31 e
  clones): é o módulo BLE mais comum do mercado hobbysta/chinês — muita
  controladora pronta e, provavelmente, a placa que vocês forem fabricar
  vai usar um desses. Isso já vem pronto como perfil de fábrica.
- **Perfis customizados por placa/marca**: como vocês vão fabricar a
  própria controladora e o próprio firmware, o formato do pacote de
  telemetria e dos comandos é escolha de vocês — o app só precisa que
  você diga o UUID, os bytes de comando, e o offset/escala de cada valor
  de telemetria (corrente, tensão, temperatura, RPM). Isso é 100%
  confiável porque não depende de adivinhar protocolo de terceiro.
- **Limites de segurança independentes e configuráveis**: nada mais de
  teto fixo tipo "25 km/h de fábrica". Cada perfil tem seu próprio limite
  de velocidade e corrente definido por vocês (dá pra configurar 70 km/h,
  mais, ou menos — quem decide é a bancada de testes, não o app).
- **Reconexão automática**: o Android frequentemente falha a primeira
  tentativa de conexão BLE (erro "status 133"); o app tenta de novo
  sozinho e mostra o motivo no log de diagnóstico.

## O que NÃO está incluído, e por quê (pra não te prometer algo que falha)

- **Xiaomi/Ninebot (M365, Pro, 1S) — leitura/escrita via app oficial**:
  pesquisei os projetos que vocês citaram (CamiAlfa/M365-BLE-PROTOCOL e
  similares). Nos modelos atuais, o acesso ao serviço de comando exige um
  **handshake de autenticação criptográfica (ECDH + HKDF + AES-CCM)**,
  não é só escrever bytes num UUID. Implementar isso corretamente é um
  projeto à parte, que exigiria testar contra o hardware real pra
  validar — não é algo que dá pra garantir funcionando sem esse teste.
  Caminho real se quiserem isso no futuro: portar a lógica de um dos
  projetos já prontos (ex. `github.com/CamiAlfa/M365-BLE-PROTOCOL`,
  `github.com/dnandha/miauth`) para dentro do `BleManager.kt`.
- **Alterar o limite "de fábrica" de velocidade/corrente em
  Xiaomi/Ninebot/Kugoo/Dualtron originais**: nesses produtos isso
  normalmente não é um comando em tempo real, é feito via firmware
  customizado (CFW) gravado por BLE — uma operação de risco real de
  "brickar" a controladora se a gravação falhar no meio. Isso é
  propositalmente fora do escopo deste app.
- **Controladoras sem BLE nenhum** (display-controladora só por fio
  serial/UART, sem rádio): fisicamente não tem como nenhum app de celular
  "conectar de verdade" nelas. Precisaria de um adaptador BLE-serial
  físico — outro projeto.

## Como compilar o APK

Veja a seção "Build" mais abaixo (Android Studio) ou use o workflow do
GitHub Actions em `.github/workflows/build-apk.yml`, que já vem pronto:
suba o projeto pro GitHub, vá na aba **Actions**, espere o ✅ verde, e
baixe o APK em **Artifacts**.

## Fluxo recomendado pra uma placa nova (fabricada por vocês ou de terceiro)

1. Grave no firmware da placa um pacote de telemetria simples, com os
   valores de corrente/tensão/temperatura/RPM em posições fixas (bytes).
   Isso facilita demais o próximo passo.
2. Aba **Explorador BLE** → conecta na placa → veja os
   serviços/características → selecione a característica de escrita →
   teste manualmente os comandos de velocidade/corrente/trava.
3. Quando os comandos estiverem confirmados, toque **"Salvar como
   perfil"**, preencha os limites de segurança e (opcional) os campos de
   telemetria (`rótulo;offset;escala`, ex: `Corrente (A);2;0.1`).
4. Vá pra aba **Bancada**: marque a confirmação de imobilidade, configure
   a rampa de corrente (início, passo, intervalo, alvo) e inicie. O app
   corta sozinho se a telemetria (se configurada) passar do limite de
   corrente/temperatura, e você sempre pode apertar **PARADA DE
   EMERGÊNCIA**.
5. Exporte o ensaio em CSV pra analisar depois numa planilha, ou gere o
   backup de parâmetros/identificação de firmware antes de mexer em
   qualquer limite, pra sempre poder voltar ao estado original.

## Build no Android Studio

1. Instale o Android Studio.
2. Abra esta pasta como projeto, deixe o Gradle sincronizar.
3. **Build > Build Bundle(s)/APK(s) > Build APK(s)**.
4. APK em `app/build/outputs/apk/debug/app-debug.apk`.

## Aviso de segurança (bancada, não uso em via pública)

Os limites de velocidade/corrente que vocês configurarem na bancada são
pra descobrir o limite seguro de uma placa em teste de laboratório —
roda presa, sem carga de rua. Usar esses mesmos limites liberados num
veículo rodando em via pública é outra decisão, com implicações legais
(limite de velocidade para "equipamento de mobilidade" varia por
regulamentação municipal/CONTRAN) e de segurança do próprio piloto, que
cabe a vocês avaliar — o app não assume nada sobre isso.
