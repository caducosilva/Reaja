# Reaja

App Android nativo (Kotlin + Jetpack Compose) para gravar videos de reacao no celular.

Enquanto voce assiste um video da galeria, o app monta um video final alternando entre a sua camera e o video original. No fim, grava mais 3 segundos da sua reacao.

> Nota: este repositorio e o app **Reaja** (`com.reaja.app`). O projeto Flutter antigo [caducosilva-reacao](https://github.com/caducosilva/caducosilva-reacao) e outra base de codigo.

## Funcionalidades

- Escolher um video do aparelho para reagir
- Escolher camera frontal ou traseira
- Gravacao inicia na camera (com microfone)
- Botao Alternar: camera <-> video em tela cheia
- Pausar / retomar com cronometro
- Indicador REC piscando
- Preferencia automatica de mic USB (ex.: Hollyland Lark M2)
- Zoom por pinca na camera
- Export 9:16 (1080x1920) em `Downloads/Reaja/`
- Doacao via Pix
- Atualizacao automatica via GitHub Releases

## Requisitos

- Android 8.0 (API 26) ou superior
- Camera e microfone
- Internet (somente para checar atualizacoes)

## Como abrir no Android Studio

1. Instale o [Android Studio](https://developer.android.com/studio)
2. Abra a pasta `Reaja`
3. Espere o Gradle sincronizar
4. Conecte um celular Android e rode o app

```bash
git clone https://github.com/caducosilva/Reaja.git
cd Reaja
```

## Build

```bash
# Debug
.\gradlew.bat assembleDebug

# Release (assine antes de distribuir)
.\gradlew.bat assembleRelease
```

## Atualizacoes (GitHub Releases)

O app consulta:

`https://api.github.com/repos/caducosilva/Reaja/releases/latest`

Quando houver versao nova:

1. Mostra dialog no app
2. Envia notificacao
3. Baixa o APK da release e pede instalacao

### Como publicar uma release

1. Em `app/build.gradle.kts`, aumente `versionCode` e `versionName` (ex.: `10001` / `1.0.1`)
2. Gere o APK (`assembleDebug` ou `assembleRelease` assinado)
3. No GitHub, crie uma release com tag `v1.0.1`
4. Anexe o `.apk` nos assets
5. (Opcional) no corpo da release, inclua `versionCode: 10001`

## Permissoes

- Camera
- Microfone
- Leitura de videos / midia
- Internet (updates)
- Notificacoes (aviso de update)
- Instalar pacotes (atualizar APK)

## Doacao (Pix)

Chave aleatoria:

```
f74458dc-2a36-49bd-9250-1cef4365ebb8
```

## Contato

- Email: [abobicarlo@gmail.com](mailto:abobicarlo@gmail.com)
- GitHub: [caducosilva](https://github.com/caducosilva)

## Licenca

MIT. Veja [LICENSE](LICENSE).
