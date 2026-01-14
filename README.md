# VoiceTap - Transcrição de Voz para Texto

> "Fale. Veja o texto. Use na hora."

**Status:** ✅ CAMADA 1 - MVP ESSENCIAL - 100% FUNCIONAL

---

## 📱 O Que É

VoiceTap é um aplicativo Android pessoal que transforma voz em texto usando OpenAI Whisper API, com cópia automática para clipboard.

### Funcionalidades Atuais (Camada 1)

✅ **Gravação de voz** (1-60 segundos)
✅ **Transcrição via OpenAI Whisper** (qualidade excelente em português)
✅ **Cópia automática para clipboard** (zero cliques)
✅ **Histórico local** (últimas 10 transcrições)
✅ **Persistência de configurações** (API Key salva)
✅ **Mensagens de erro claras** (em português)
✅ **Validações robustas** (gravação curta, sem internet, etc.)

---

## 🚀 Como Usar

### 1. Primeira Vez (Setup Inicial)

1. **Abrir o app VoiceTap**
2. **Inserir API Key da OpenAI:**
   - Obter em: https://platform.openai.com/api-keys
   - Colar no campo "API Key da OpenAI"
   - Clicar "Testar API" → deve aparecer "✓ Formato válido"
3. **Pronto!** A API Key fica salva para sempre.

### 2. Uso Diário

1. **Abrir o app**
2. **Clicar "Gravar"**
3. **Falar naturalmente** (1-60 segundos)
4. **Clicar "Parar"**
5. **Aguardar** processamento (5-15 segundos)
6. **Texto aparece** e é **copiado automaticamente**
7. **Ir para outro app** (WhatsApp, Notes, etc.)
8. **Colar** (segurar dedo → "Colar")

**Máximo 2 toques:** Gravar → Parar

---

## 🎯 Casos de Uso

- Enviar mensagens de WhatsApp sem digitar
- Fazer anotações rápidas
- Escrever e-mails
- Capturar ideias rapidamente
- Qualquer situação onde digitar é lento ou inconveniente

---

## 📊 Especificações Técnicas

### Ambiente de Desenvolvimento
- **MacBook:** M3 Pro
- **Android Studio:** Última versão
- **Device de Teste:** Samsung S25+ (Android 14/15)
- **Linguagem:** Kotlin
- **Min SDK:** API 24 (Android 7.0)
- **Target SDK:** API 36 (Android 15)

### Dependências Principais
```kotlin
// Networking
implementation("com.squareup.okhttp3:okhttp:4.12.0")

// Coroutines
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

// Logging
implementation("com.jakewharton.timber:timber:5.0.1")
```

### Permissões
- `RECORD_AUDIO` - Gravação de voz
- `INTERNET` - Chamadas à API Whisper
- `ACCESS_NETWORK_STATE` - Detectar conexão
- `VIBRATE` - Feedback tátil (futuro)

---

## 📁 Estrutura do Projeto

```
app/src/main/java/com/voicetap/
├── VoiceTapApplication.kt           # Inicialização (Timber)
├── MainActivity.kt                  # Activity principal
├── data/
│   ├── TranscriptionRecord.kt       # Modelo de dados
│   └── HistoryRepository.kt         # Gerenciamento do histórico
├── managers/
│   ├── AudioRecorder.kt             # Gravação de áudio
│   └── TranscriptionManager.kt      # API OpenAI Whisper
├── adapters/
│   └── HistoryAdapter.kt            # RecyclerView do histórico
└── utils/
    └── Constants.kt                 # Constantes centralizadas

app/src/main/res/layout/
├── activity_main.xml                # Layout principal
└── item_history.xml                 # Item do histórico
```

---

## 🧪 Testes Realizados

| Teste | Status | Observação |
|-------|--------|------------|
| Gravação 60s | ✅ PASSOU | Para automaticamente |
| Histórico limite 10 | ✅ PASSOU | Remove mais antigo |
| Persistência API Key | ✅ PASSOU | Salva entre sessões |
| Sem internet | ✅ PASSOU | Mensagem clara |
| Gravação < 1s | ✅ PASSOU | Rejeita com mensagem |
| API Key inválida | ✅ PASSOU | Detecta na transcrição |

**Total:** 6/6 testes passaram
**Bugs encontrados:** 3 (todos corrigidos)
**Crashes:** Zero
**Qualidade da transcrição:** Excelente

---

## 🐛 Problemas Conhecidos e Soluções

### Transcrição "estranha" em alguns casos

**Quando acontece:**
- Pausas muito longas durante gravação
- Repetições monótonas (ex: contagem de números)
- Parar no meio de uma frase

**Solução:**
- Falar naturalmente
- Evitar pausas longas (>3 segundos)
- Completar frases antes de parar

### Botão "Testar API" valida apenas formato

**Comportamento atual:**
- "✓ Formato válido" aparece se API Key começa com `sk-`
- Não faz chamada real à API OpenAI
- Validação real acontece na primeira transcrição

**Por quê:**
- Evita gastar créditos OpenAI desnecessariamente
- App de uso pessoal, não precisa de validação rigorosa no setup

---

## 🔄 Roadmap - Próximas Camadas

### CAMADA 2: Usabilidade Diária (Próximo)
- [ ] Tocar no histórico para copiar texto novamente
- [ ] Botão "Copiar" no texto transcrito atual
- [ ] Reproduzir áudio original de gravações antigas
- [ ] Feedback visual melhorado (contador de tempo em tempo real)
- [ ] Feedback tátil (vibração ao gravar/parar)
- [ ] Deletar itens do histórico

### CAMADA 3: Confiabilidade e Privacidade
- [ ] Transcrição offline (Vosk PT-BR)
- [ ] Fallback automático se sem internet
- [ ] Reprocessar gravações que falharam
- [ ] Indicador de modo (online/offline)

### CAMADA 4: Workflow Mobile
- [ ] Botão flutuante sobre outros apps
- [ ] Foreground Service
- [ ] Gravar de qualquer app
- [ ] Notificação quando transcrição pronta

---

## 📝 Desenvolvimento

### Metodologia: Speed-to-Value

Este projeto segue o framework **Speed-to-Value**, priorizando:
1. **Funcional antes de bonito**
2. **Núcleo primeiro, interface depois**
3. **Entregas incrementais testáveis**
4. **Feedback rápido e iterações**

**Resultado:** MVP funcional em 2 horas de desenvolvimento.

### Lição Aprendida

> "API funcionando sem botão já me atende, mas botão sem API não adianta nada."

Construir a integração com Whisper API PRIMEIRO foi crucial para o sucesso.

---

## 🔧 Como Continuar o Desenvolvimento

### Se Este README for Lido em Outra Sessão/Chat:

1. **Ler CHANGELOG.md completo** - Histórico detalhado de tudo que foi feito
2. **Ler PRÓXIMOS_PASSOS.md** - Instruções para Camada 2
3. **Abrir projeto no Android Studio:** `/Users/daniloblima/AndroidStudioProjects/VoiceTap`
4. **Conectar Samsung S25+:** `adb devices`
5. **Build → Run** para validar que tudo funciona

### Logs

Ver logs em tempo real:
```bash
adb logcat | grep -E "VoiceTap|Timber"
```

Salvar logs em arquivo:
```bash
adb logcat -d | grep -E "VoiceTap|Timber" > ~/Desktop/voicetap-logs.txt
```

---

## 💾 Backup e Versionamento

**Importante:** Este é um app pessoal. Considerar:

1. **Git para versionamento:**
   ```bash
   cd /Users/daniloblima/AndroidStudioProjects/VoiceTap
   git init
   git add .
   git commit -m "Camada 1 - MVP Essencial completo"
   ```

2. **Não versionar:**
   - API Keys no código (já está só em SharedPreferences)
   - Arquivos de áudio gerados
   - Build outputs

3. **Criar .gitignore:**
   - Android Studio gera automaticamente
   - Validar que `local.properties` está ignorado

---

## 📞 Suporte

Este é um projeto pessoal desenvolvido com Claude Code seguindo metodologia Speed-to-Value.

**Documentação completa:**
- `CHANGELOG.md` - Histórico detalhado de desenvolvimento
- `PRÓXIMOS_PASSOS.md` - Guia para Camada 2
- `speed-to-value-framework.md` - Metodologia utilizada
- `voicetap-especificacao-v2.md` - Especificação original completa

---

## 🏆 Créditos

**Desenvolvedor:** Danilo Lima
**Assistente IA:** Claude Code (Anthropic)
**Metodologia:** Speed-to-Value Framework
**Data:** 13 de janeiro de 2026
**Tempo de desenvolvimento:** ~2 horas
**Status:** ✅ CAMADA 1 COMPLETA E FUNCIONAL

---

**Versão:** 1.0 (Camada 1)
**Última atualização:** 13 de janeiro de 2026
