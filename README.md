![Reaja](documentacao/imagens/capa.png)

# Reaja

Grava a sua reação enquanto você assiste a um vídeo do celular, e entrega o vídeo pronto para postar.

| | |
| :-- | :-- |
| Aparelho | Android 8 ou mais novo |
| Linguagem | Kotlin e Jetpack Compose |
| Resultado | MP4 vertical de 1080 x 1920 em `Downloads/Reaja` |
| Licença | [MIT](LICENSE) |

<p>
  <img src="documentacao/imagens/tela-1.png" width="250" alt="Tela inicial">
</p>

## Usar

1. Toque em **Escolher vídeo**.
2. Escolha a câmera da frente ou a de trás.
3. Grave. **Alternar** troca entre você e o vídeo.
4. No fim, são gravados mais 3 segundos da sua reação e o vídeo é montado.

## Como funciona

```text
 vídeo da galeria          câmera e microfone
        |                          |
        +-----------+--------------+
                    v
           gravação com os cortes      cada toque em Alternar marca um corte
                    |
                    v
           mais 3 segundos seus
                    |
                    v
           montagem em 1080 x 1920
                    |
                    v
           Downloads/Reaja
```

## Detalhes

- Pausa e continua, com cronômetro na tela.
- Aproxima a câmera com dois dedos.
- Usa sozinho o microfone USB quando há um conectado.
- Avisa quando sai versão nova neste repositório.

## Permissões

| Permissão | Para quê |
| :-- | :-- |
| Câmera e microfone | Gravar você |
| Vídeos | Abrir o vídeo escolhido |
| Internet, notificações e instalação | Avisar e instalar versão nova |

Nada do que você grava sai do aparelho.

## Compilar

Precisa de JDK 17 ou mais novo e do Android SDK 35.

```bat
git clone https://github.com/caducosilva/Reaja.git
cd Reaja
gradlew.bat assembleDebug
```

## Histórico

| Versão | Data | Mudança |
| :-- | :-- | :-- |
| 1.1.0 | 26/12/2026 | Visual novo e documentação refeita |
| 1.0.0 | | Primeira versão |

## Apoie

Se ajudou, um Pix é bem-vindo: `f74458dc-2a36-49bd-9250-1cef4365ebb8`

Feito por [Carlos Eduardo](https://github.com/caducosilva), sob licença [MIT](LICENSE).
