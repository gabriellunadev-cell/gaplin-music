# Observabilidade — Gaplin Music

Versão: 1.4.43 — branch `release/1.4.40-background-playback-queue`
Data: 8 de dezembro de 2026

## O que existe hoje

- **`GaplinLog` (`app/src/main/java/com/gaplin/music/GaplinLog.kt`)**: wrapper
  central sobre `android.util.Log` (tag `Gaplin/<área>`). `d`/`i` só em debug;
  `w`/`e` sempre, para falhas aparecerem no logcat do aparelho.
- **Logs ligados**: falha de download (`GaplinDownloadWorker`, com número da
  tentativa), conclusão de download, falha ao carregar mais resultados e
  falha ao carregar canal/playlist (`YouTubeSearchRepository`).
- **Regra de privacidade**: nunca registrar termos de busca, URLs com
  identificadores, cookies ou nomes de arquivo. Só eventos, contagens e
  mensagens de erro.

## Como ver os logs no aparelho

```sh
adb logcat -s "Gaplin/*"
```

## Próximo passo: crash reporting (preparado, sem conta criada)

1. Criar o projeto no Firebase Console e ativar o Crashlytics (ou criar a
   conta no Sentry).
2. Adicionar o plugin/dependência do Crashlytics (ou do Sentry) no
   `app/build.gradle.kts`.
3. Implementar `GaplinLog.CrashReporter` chamando o SDK escolhido e
   atribuir em `GaplinLog.reporter` na inicialização do app (`MainActivity`).
4. Sem conta criada, `reporter` fica `null` e nada é enviado — o log local
   continua funcionando.

> Nenhuma conta Firebase/Sentry foi criada nesta versão, por decisão: criar
> a conta exige login do Gabriel no console do provedor. A política de
> privacidade (`PRIVACY.md`) já informa que o app hoje **não tem** relatório
> de crashes; atualize-a quando o crash reporting for ativado.
