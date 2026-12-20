# Family Guard (Android Nativo)

Aplicativo Android nativo de controlo parental transparente, desenvolvido em **Kotlin**, **Jetpack Compose**, **Material Design 3**, **Firebase Auth (Google Sign-In)**, **Cloud Firestore**, **Firebase AI Logic**, **Room Database**, **WorkManager** e **BiometricPrompt**.

## Funcionalidades Implementadas (APK Único)

- **Ecrã Inicial e Autenticação:** Escolha entre *Pai / Encarregado* ou *Filho*, Google Sign-In via Jetpack Credential Manager e bloqueio biométrico no painel parental.
- **Emparelhamento Seguro:** Geração de códigos temporários de 6 caracteres (expiração de 15 min, uso único) e **QR Code** real (ZXing).
- **Painel Principal do Pai:** Múltiplos filhos, estado online/offline, modelo, bateria e carregamento, última sincronização, tempo de utilização, notificações partilhadas, última localização e banner crítico SOS.
- **Gestão de Notificações Transparente:** Serviço opcional `NotificationListenerService` com `SensitiveDataFilter` que exclui automaticamente palavras-passe, códigos OTP/2FA e dados bancários.
- **Localização e Zonas Seguras:** Permissão runtime de GPS (`FusedLocationProviderClient`), zonas Casa/Escola, histórico autorizado e abertura directa no Google Maps.
- **Controlo de Aplicações e Tempo de Ecrã:** Limites diários, horários de estudo/descanso e regras por aplicação (preservando chamadas de emergência).
- **Sistema de Emergência SOS e Alertas Automáticos:** Botão SOS no Modo Filho enviando alerta, bateria e localização GPS; toggles individuais para todos os 8 tipos de alertas.
- **Assistente Parental Inteligente (Firebase AI Logic):** Análise estruturada em JSON via `gemini-4-hydrogen` (com failover automático para `gemini-3.5-flash-lite`), activada apenas com consentimento explícito.
- **Funcionamento Offline:** Cache local em **Room Database** e fila de sincronização deduplicada via **WorkManager**.
- **Registo de Auditoria e Privacidade:** Histórico transparente de acessos parentais, gestão de encarregados e eliminação completa de dados.

## Como Compilar o APK no Android Studio

1. Abra o projecto no Android Studio (Ladybug ou superior).
2. Certifique-se de que o ficheiro `app/google-services.json` está presente (já provisionado pelo ambiente).
3. Execute **Build > Build Bundle(s) / APK(s) > Build APK(s)** ou via terminal:
   ```bash
   ./gradlew :app:assembleDebug
   ```

## Serviços Opcionais na Consola do Firebase / Google Cloud

- **Push Notifications (Firebase Cloud Messaging):** Active o produto Cloud Messaging no Firebase Console e adicione `firebase-messaging` se pretender alertas push com o ecrã desligado.
- **Mapas Vectoriais Embutidos:** Para renderizar tiles nativos do Google Maps dentro do ecrã, gere uma chave em Google Cloud Console (*Maps SDK for Android*) e defina `MAPS_API_KEY` no painel de segredos / `.env`.

## Publicação no GitHub

```bash
git init
git add .
git commit -m "Versão inicial do Family Guard"
git remote add origin https://github.com/SEU_UTILIZADOR/family-guard.git
git push -u origin main
```

## Testes Automatizados

- **Testes unitários e privacidade:** `./gradlew :app:testDebugUnitTest`
- **Regras de segurança Firestore:** `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js`
