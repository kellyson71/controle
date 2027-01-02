# Controle

Aplicativo Android que usa o celular como touchpad, teclado e painel de um Mac e de um PC Linux, pelo Tailscale.

- Touchpad com rolagem contínua e embalo, rodinha, teclado, texto ditado e atalhos editáveis.
- Tela do computador em vídeo H.264 feito pelo chip gráfico, com resolução que acompanha a rede (432p a 1080p). Sem a ponte, por VNC.
- Em pé, a imagem ampliada usa a tela toda e passa por trás dos botões; dá para clicar direto nela.
- Arquivos recentes do computador, com miniatura: um toque baixa para o celular.
- Painel com processos, Wi-Fi e Bluetooth.
- Opcional e desligado por padrão: agentes do computador veem os arquivos do celular por 1 hora (comando `celular`). Apagar sempre pede confirmação na tela.
- Bateria, uso, volume, brilho e música do computador; suspender, bloquear e ligar de novo pela rede.
- Copiar e colar entre os dois, fotos e arquivos pelo Compartilhar do Android, e um widget com bateria e uso dos dois computadores, música, print direto para o celular, bloquear, suspender e ligar.
- Pedido rápido a um agente de terminal e controle remoto do Claude Code e do Codex.
- **Abertos:** janelas do computador com controles próprios por programa, conversas de agentes de terminal e terminais que continuam rodando no computador (tmux).
- Atualização pelas releases deste repositório.

## Usar

1. Instale o Tailscale no celular e nos computadores.
2. **Mac:** ligue Ajustes do Sistema → Geral → Compartilhamento → Gerenciamento Remoto. O login é o do Mac.
   **Linux (Hyprland):** rode o `wayvnc` com `enable_auth=true`, certificado TLS, usuário e senha.
3. Baixe o `Controle.apk` em [Releases](../../releases/latest), abra e toque em **Entrar** para configurar cada computador.
4. Para rolagem fina, janelas, sessões e terminais, instale a ponte em cada computador, com o nome do celular no Tailscale:

```bash
ponte/instalar.sh nome-do-celular
```

A ponte só escuta no endereço do Tailscale, só aceita esse aparelho e exige a chave trocada no primeiro uso (24 h para parear; depois, `ponte.py parear`). Quem tem essa chave pode abrir terminais no computador: use só com um celular seu.

**Vídeo no Mac:** precisa das ferramentas de linha de comando do Xcode e da permissão Gravação de Tela para `tela`, em `~/.local/share/controle-ponte`. **No Linux:** `wf-recorder` e uma placa com VAAPI.

**Ligar o PC suspenso:** no Linux, rode `sudo ponte/acordar.sh`. O outro computador, ligado na mesma rede, manda o pacote que o acorda. Desligado por completo, só por cabo e com Wake-on-LAN na BIOS.

`ts-pausa 60` desliga o Tailscale por 60 minutos e religa sozinho (`ts-pausa 0` religa antes). Em chamadas do Discord a pausa pode ser automática, com chave no aplicativo.

## Compilar

JDK 21 e Android SDK. `./gradlew assembleRelease` gera a versão sem dados. Para uma versão já configurada para os seus computadores, crie `pessoal.properties` (fora do git):

```properties
mac.nome=Mac
mac.ip=100.x.y.z
mac.usuario=voce
mac.senha=...
pc.nome=Linux
pc.ip=100.x.y.z
pc.usuario=voce
pc.senha=...
```

Esse APK contém as senhas: não compartilhe. `testes/confere.py` barra a publicação de um APK com esses dados.

## Licenças

Sons: `LICENCA-SONS.md`. Efeitos adaptados do React Bits: `LICENCA-REACTBITS.md`. Logos pertencem aos seus donos.
