# PRÓXIMOS PASSOS - VoiceTap Camada 2

> **Para usar em nova sessão/chat:** Leia este arquivo COMPLETAMENTE antes de começar a implementar.

---

## 📍 Onde Estamos

✅ **CAMADA 1 - MVP ESSENCIAL:** 100% COMPLETA E VALIDADA

**O que funciona:**
- Gravação de voz (1-60s)
- Transcrição via Whisper API
- Cópia automática para clipboard
- Histórico (10 itens)
- Persistência de API Key
- Validações e mensagens de erro

**Qualidade:** Zero crashes, 6/6 testes passaram, funciona perfeitamente.

---

## 🎯 Próximo Objetivo: CAMADA 2 - Usabilidade Diária

**Valor a entregar:** "Consigo usar todos os dias sem esforço."

---

## 📝 Melhorias Identificadas pelo Usuário

### 1. Tocar no Histórico para Copiar Texto (PRIORIDADE ALTA)

**Problema atual:**
- Histórico mostra textos, mas é só visual
- Não tem como copiar um texto antigo novamente
- Se perdeu o clipboard, não tem como recuperar

**Solução:**
- Tocar em um item do histórico → copia o texto para clipboard
- Toast: "Texto copiado!"

**Implementação:**
- Adicionar `setOnClickListener` no `HistoryAdapter`
- Usar `ClipboardManager` para copiar
- Mostrar Toast de confirmação

---

### 2. Botão "Copiar" no Texto Transcrito Atual (PRIORIDADE ALTA)

**Problema atual:**
- Texto transcrito aparece na tela
- É copiado automaticamente UMA VEZ
- Se usuário perdeu o clipboard (copiou outra coisa), não pode copiar de novo
- Texto não é selecionável

**Solução:**
- Adicionar botão "Copiar" ao lado do TextView de transcrição
- Ao clicar, copia o texto novamente
- Toast: "Texto copiado!"

**Implementação:**
- Adicionar Button no layout abaixo do `transcriptionTextView`
- Listener que chama `copyToClipboard()`
- Mostrar/esconder botão conforme tem texto ou não

---

### 3. Reproduzir Áudio Original (PRIORIDADE MÉDIA)

**Funcionalidade:**
- Tocar LONGO (long press) no item do histórico → reproduz áudio original
- Útil para verificar se transcrição está correta

**Implementação:**
- Adicionar `setOnLongClickListener` no `HistoryAdapter`
- Usar `MediaPlayer` para reproduzir arquivo de áudio
- Feedback visual/sonoro durante reprodução

---

### 4. Feedback Visual Melhorado (PRIORIDADE MÉDIA)

**Funcionalidades:**
- Contador de tempo em tempo real durante gravação (ex: "00:05 / 01:00")
- Indicador visual piscante (vermelho) durante gravação
- Animação de loading durante "Processando..."

**Implementação:**
- Timer em `AudioRecorder` que atualiza UI via callback
- AnimationDrawable ou ProgressBar animado
- Lottie (opcional, se quiser animações mais ricas)

---

### 5. Feedback Tátil (PRIORIDADE BAIXA)

**Funcionalidades:**
- Vibração curta ao clicar "Gravar"
- Vibração curta ao clicar "Parar"
- Vibração dupla quando transcrição pronta

**Implementação:**
- Usar `Vibrator` service
- Vibrar em momentos específicos
- Permissão `VIBRATE` já está no Manifest

---

### 6. Deletar Itens do Histórico (PRIORIDADE BAIXA)

**Funcionalidade:**
- Swipe para deletar item do histórico
- Confirmar antes de deletar

**Implementação:**
- `ItemTouchHelper` no RecyclerView
- Dialog de confirmação
- Chamar `historyRepository.delete(record)`

---

## 🏗️ Arquitetura das Mudanças

### Arquivos a Modificar:

1. **activity_main.xml**
   - Adicionar Button "Copiar" abaixo de `transcriptionTextView`
   - (Opcional) Adicionar TextView para contador de tempo

2. **MainActivity.kt**
   - Listener para botão "Copiar"
   - Mostrar/esconder botão conforme tem texto

3. **HistoryAdapter.kt**
   - `setOnClickListener` → copiar texto
   - `setOnLongClickListener` → reproduzir áudio (opcional)

4. **item_history.xml**
   - (Opcional) Adicionar ícone de reprodução

### Arquivos a Criar:

5. **AudioPlayer.kt** (se implementar reprodução)
   - MediaPlayer wrapper
   - Interface `PlaybackCallback`

---

## 🚀 Ordem de Implementação Recomendada

### Sprint 1: Copiar do Histórico (30 minutos)
1. Editar `HistoryAdapter.kt` → adicionar click listener
2. Copiar texto para clipboard
3. Mostrar Toast
4. **Testar:** Tocar em item → texto copiado

### Sprint 2: Botão Copiar no Texto Atual (20 minutos)
1. Editar `activity_main.xml` → adicionar Button
2. Editar `MainActivity.kt` → listener do botão
3. Mostrar/esconder botão dinamicamente
4. **Testar:** Fazer transcrição → clicar botão → texto copiado

### Sprint 3: Reproduzir Áudio (1 hora) - OPCIONAL
1. Criar `AudioPlayer.kt`
2. Long press no histórico → reproduzir
3. Feedback visual durante reprodução
4. **Testar:** Long press → áudio toca

### Sprint 4: Feedback Visual (1 hora) - OPCIONAL
1. Contador de tempo durante gravação
2. Indicador vermelho piscante
3. **Testar:** Gravar → ver contador

### Sprint 5: Feedback Tátil (30 minutos) - OPCIONAL
1. Vibração ao gravar/parar
2. **Testar:** Sentir vibração

---

## 📋 Checklist de Implementação

### Antes de Começar
- [ ] Ler README.md
- [ ] Ler CHANGELOG.md completo
- [ ] Abrir projeto no Android Studio
- [ ] Conectar Samsung S25+
- [ ] `adb devices` → confirmar device conectado
- [ ] Build → Run → validar que app funciona

### Durante Implementação (Para Cada Feature)
- [ ] Implementar código
- [ ] Build → Make Project
- [ ] Run no S25+
- [ ] Testar funcionalidade
- [ ] Ver logs: `adb logcat | grep VoiceTap`
- [ ] Atualizar CHANGELOG.md com o que foi feito

### Ao Finalizar Camada 2
- [ ] Todos os critérios de sucesso atingidos
- [ ] Zero crashes
- [ ] Testes de usabilidade passaram
- [ ] CHANGELOG.md atualizado
- [ ] README.md atualizado (adicionar features da Camada 2)

---

## 🧪 Critérios de Sucesso - Camada 2

- [ ] Posso copiar texto de qualquer item do histórico com 1 toque
- [ ] Posso copiar o texto transcrito atual novamente (botão)
- [ ] (Opcional) Posso ouvir áudio original de qualquer gravação
- [ ] (Opcional) Vejo contador de tempo durante gravação
- [ ] (Opcional) Sinto vibração ao gravar/parar
- [ ] App continua estável (zero crashes)

---

## 💡 Dicas Importantes

### 1. Speed-to-Value
- Implementar features INCREMENTALMENTE
- Testar cada feature antes de passar para próxima
- Não precisa fazer tudo de uma vez
- Priorizar o que o usuário pediu (copiar do histórico e botão copiar)

### 2. Logs
- Sempre adicionar `Timber.d()` em novos métodos
- Facilita debug
- Mantém padrão do projeto

### 3. Mensagens em Português
- Todos os Toasts, erros, etc. em PT-BR
- Manter consistência com Camada 1

### 4. Testar no Device Físico
- SEMPRE testar no Samsung S25+
- Emulador não é suficiente
- Validar experiência real de usuário

---

## 🔍 Se Algo Der Errado

### Build Failed
1. Ler erro completo na aba "Build"
2. Copiar mensagem de erro
3. Analisar qual arquivo está com problema
4. Corrigir e tentar de novo

### App Trava
1. Ver logs: `adb logcat | grep -E "VoiceTap|AndroidRuntime"`
2. Procurar por "FATAL EXCEPTION"
3. Analisar stack trace
4. Corrigir e rebuild

### Feature Não Funciona
1. Adicionar mais logs `Timber.d()` no código
2. Rebuild → Run
3. Executar ação no app
4. Ver logs e entender o que está acontecendo

---

## 📚 Referências Úteis

### Dentro do Projeto
- `CHANGELOG.md` - Histórico completo de desenvolvimento
- `README.md` - Visão geral e como usar
- `speed-to-value-framework.md` - Metodologia
- `voicetap-especificacao-v2.md` - Especificação original

### Código Existente Para Referenciar
- `MainActivity.kt` - Como usar ClipboardManager (linha 240-245)
- `HistoryRepository.kt` - Como gerenciar histórico
- `AudioRecorder.kt` - Como usar MediaRecorder (base para MediaPlayer)

---

## 🎯 Objetivo Final da Camada 2

**Quando terminada, a Camada 2 deve permitir:**

1. **Recuperar qualquer texto do histórico** com 1 toque
2. **Recopiar o texto atual** se perdeu o clipboard
3. **(Opcional)** Ouvir qualquer áudio antigo
4. **(Opcional)** Feedback visual/tátil melhorado

**Resultado:** App ainda mais usável no dia a dia, sem frustrações.

---

## ✅ Pronto para Começar!

Quando abrir nova sessão/chat:

1. **Abrir este arquivo primeiro**
2. **Ler CHANGELOG.md**
3. **Validar que app funciona** (Build → Run)
4. **Começar pelo Sprint 1** (copiar do histórico)
5. **Ir incrementalmente**

**Boa sorte e bom desenvolvimento!** 🚀

---

**Criado em:** 13 de janeiro de 2026
**Para:** Continuação do desenvolvimento VoiceTap
**Status Atual:** Camada 1 completa, pronto para Camada 2
