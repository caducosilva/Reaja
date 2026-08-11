# Reaja

Aplicativo Android nativo para gravação de vídeos de reação (Reaction Videos) com câmera frontal e traseira simultâneas.

---

## O problema

1. **O que é:** O **Reaja** é um aplicativo Android desenvolvido em Kotlin.
2. **Qual necessidade ataca:** Permite gravar a reação do usuário enquanto assiste a um vídeo ou conteúdo na tela.
3. **Por que existe:** Fazer vídeos de reação exige softwares de edição complexos no PC.
4. **Qual o objetivo:** Permitir gravar a reação diretamente no celular de forma simples e rápida.

---

## Recursos

- ✅ **Gravação Simultânea:** Captura o vídeo em reprodução e a expressão do usuário via câmera frontal.
- ✅ **Ajuste de Janela:** Redimensione e mova a janela da sua câmera pela tela.
- ✅ **Exportação Direta:** Salva o vídeo final compilado na galeria do celular.

---

## Instalação

### Pré-requisitos
- Android 8.0 ou superior

### Compilação
```bash
git clone https://github.com/caducosilva/Reaja.git
cd Reaja
./gradlew assembleDebug
```

---

## Como usar

1. Abra o app Reaja.
2. Escolha o vídeo que deseja assistir.
3. Toque em **Iniciar Reação** para gravar a tela junto com a câmera.

---

## Configuração

| Propriedade | Valor |
|---|---|
| `minSdk` | 26 |
| `targetSdk` | 34 |

---

## Detalhes técnicos relevantes

- **Linguagem:** Kotlin + Camera2 API.

---

## Testes

```bash
./gradlew test
```

---

## Problemas comuns

| Mensagem de erro | Causa provável | Solução |
|---|---|---|
| `Camera permission required` | Permissão de câmera negada | Permita o acesso à câmera nas permissões do Android |

---

## Apoie o projeto

Se este projeto te ajudou, considere fazer uma doação via PIX:

```
f74458dc-2a36-49bd-9250-1cef4365ebb8
```

---

## Licença

[MIT](LICENSE) — Carlos Eduardo
