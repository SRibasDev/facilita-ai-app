# FacilitaAi

O FacilitaAi ajuda entregadores de moto a decidir quais ofertas compensam mais. O app compara valor, distância, duração prevista e custos da moto, organiza o turno e registra os ganhos no aparelho.

## O que o app resolve

- **Comparar ofertas de valores e durações diferentes.** O ranking destaca o maior lucro estimado por hora entre as ofertas com dados suficientes.
- **Concentrar a decisão em uma tela.** O entregador pode aceitar ou recusar uma oferta no FacilitaAi. Quando a notificação oferece uma ação compatível e o acesso foi autorizado, o app envia a decisão à plataforma de origem.
- **Acompanhar o que sobra.** O histórico registra receita, custo estimado e distância. A aba Mapa agrupa os ganhos por região e faixa de horário.

## Instalar no Android

A versão de teste **0.2.0** roda no **Android 8 ou superior**.

1. Abra a página de download no celular. Se aparecer uma tela de login, use a conta do ChatGPT que tem acesso à página privada. [Baixar o APK do FacilitaAi](https://facilitaai-apk.effortlesstapir16.chatgpt.site)
2. Toque em **Baixar o APK de teste** e abra `facilitaai-0.2.0-debug.apk` quando o download terminar.
3. Se o Android pedir autorização para instalar pelo navegador ou gerenciador de arquivos, conceda a permissão solicitada e conclua a instalação.
4. Abra **FacilitaAi**. O APK publicado pode ser instalado sobre a versão publicada anterior, preservando o histórico local.

Se a página estiver indisponível, você pode gerar o APK localmente. [Instruções de compilação](#compilar-e-instalar-pelo-código-fonte)

## Telas

As capturas mostram o app com dados simulados.

| Início | Ganhos |
| --- | --- |
| <img src="docs/imagens/inicio.png" width="240" alt="Turno em andamento com ofertas, lucros por hora e botões Aceitar e Recusar"> | <img src="docs/imagens/ganhos.png" width="240" alt="Resumo da receita, lucro estimado, custos e distância com filtros de histórico"> |

| Mapa | Ajustes |
| --- | --- |
| <img src="docs/imagens/mapa.png" width="240" alt="Ganhos por região, filtros de horário e opção para abrir a região no mapa"> | <img src="docs/imagens/ajustes.png" width="240" alt="Campos de custos da moto e botão fixo Salvar ajustes"> |

## Primeiro turno em simulação

1. Em **Início**, toque em **Iniciar turno**. O app cria ofertas fictícias de iFood, 99Food e Uber.
2. Compare as ofertas e toque em **Aceitar** ou **Recusar**. A simulação permite experimentar o fluxo dentro do FacilitaAi.
3. Ao concluir uma entrega ativa, informe o bairro e a cidade se quiser que ela apareça no **Mapa**. Em **Ganhos**, confira a receita, a distância e o custo estimado, com filtros por data e plataforma.
4. Em **Ajustes**, configure combustível, consumo, manutenção e meta. Na seção **Simulação**, experimente falha, resultado incerto ou encaminhamento manual. A opção **Incluir oferta incompleta** vale para o próximo lote gerado.

O app guarda a estimativa de custo ao aceitar a oferta. O histórico da entrega concluída usa essa estimativa mesmo se os ajustes de combustível ou manutenção mudarem durante a corrida. Ganhos simulados e ganhos do turno por notificações ficam separados.

## Turno por notificações

1. Em **Ajustes**, selecione os apps de entrega que autoriza, salve e toque em **Autorizar acesso às notificações**. Conceda a permissão ao FacilitaAi nas configurações do Android.
2. Em **Início**, toque em **Iniciar por notificações**. Durante esse turno, o FacilitaAi interpreta no aparelho as ofertas reconhecidas dos apps oficiais selecionados. Os dados reconhecidos têm uma janela local de dois minutos para comparação.
3. Ao decidir, toque em **Aceitar** ou **Recusar** e confirme. Com **Usar ações das notificações** ativo, o FacilitaAi aciona o botão compatível que o app de entrega disponibilizou na notificação por meio de um `PendingIntent` do Android. Ative a opção quando a plataforma autorizar esse uso. [Ações de notificação no Android](https://developer.android.com/reference/android/app/Notification.Action)
4. Use **Abrir** para decidir no app de origem ou verificar o resultado da ação enviada. Registre o resultado no FacilitaAi. Enquanto um resultado estiver incerto, o app bloqueia novas decisões para evitar aceites simultâneos.

No Android 13 ou superior, o sistema pode bloquear o acesso às notificações de apps instalados via APK. Se aparecer **Configuração restrita**, abra **Configurações → Apps → FacilitaAi**, toque no menu de três pontos, selecione **Permitir configurações restritas** e volte para autorizar o acesso às notificações. [Configurações restritas do Android](https://support.google.com/android/answer/12623953?hl=pt-BR)

A compatibilidade com as notificações e ações de cada plataforma ainda precisa ser validada com contas reais de entregador. Para testar sem acessar os apps de entrega, use o turno simulado.

### Alertas e navegação

- **Alerta sonoro** toca quando chega uma oferta reconhecida. Use **Testar som** em Ajustes para conferir no aparelho.
- **Cartão flutuante** mostra ofertas com o FacilitaAi em segundo plano. Ative o cartão, autorize a sobreposição no Android e use **Testar cartão**.
- **Mapa** reúne o histórico por região e faixa de horário e abre a região no app de mapas. Informe o bairro e a cidade ao concluir a entrega para alimentar essa aba.
- **Navegar para entrega** abre o destino informado durante uma entrega ativa. Para usar **Navegar para casa**, salve o endereço opcional em Ajustes.

## Como o lucro é estimado

```text
Custo por km = preço do litro ÷ consumo em km/L + reserva de manutenção por km
Custo da entrega = distância × custo por km
Lucro estimado = valor da oferta − custo da entrega
Lucro estimado por hora = lucro estimado × 60 ÷ duração prevista em minutos
```

Com gasolina a R$ 6,20/L, consumo de 35 km/L e manutenção de R$ 0,15/km, o custo fica em torno de R$ 0,327/km. Uma oferta de R$ 18,50 por 5,2 km e 22 minutos deixa cerca de **R$ 16,80** depois desses custos, ou **R$ 45,82 por hora**. As ofertas incompletas aparecem sinalizadas para revisão.

## Compilar e instalar pelo código-fonte

Use **JDK 17 ou superior**, **Android SDK 35** e o Gradle Wrapper do projeto. Para clonar, autentique-se no GitHub com acesso ao repositório privado. Ao usar o Android Studio, abra a pasta clonada e sincronize o Gradle.

```sh
git clone https://github.com/SRibasDev/facilita-ai-app.git
cd facilita-ai-app
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

No PowerShell, execute `.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` na pasta do projeto. Se o Gradle precisar da localização do SDK, ajuste-a no Android Studio ou no `local.properties` da sua máquina.

O build gera `app/build/outputs/apk/debug/app-debug.apk`. Abra o APK no aparelho ou instale com o ADB em um Android com depuração USB ativada.

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Uma atualização pelo Android exige que os dois APKs usem a mesma assinatura. Para atualizar a versão de teste já instalada, use o APK da página de download.

## Arquitetura e dados

```mermaid
flowchart LR
    A[Ofertas simuladas] --> C[Motor do turno]
    B[Notificações autorizadas] --> N[Leitor de ofertas]
    N --> C
    C --> D[DataStore local]
    D --> E[Interface Compose]
    E --> C
```

- `domain` reúne os modelos, o cálculo, o simulador e o serviço de turno. Cada decisão reserva a oferta antes do envio e registra o resultado na sessão.
- `platform` lê as notificações autorizadas e usa recursos do Android para alertas, cartão flutuante e abertura de apps de entrega ou mapas. O leitor avalia apenas os apps selecionados no turno por notificações. [NotificationListenerService](https://developer.android.com/reference/android/service/notification/NotificationListenerService)
- `data` grava os ajustes, o turno, a decisão pendente e o histórico com DataStore. O app processa localmente o texto recebido e guarda os dados reconhecidos da oferta.
- `ui` contém as quatro abas em Jetpack Compose. O endereço de casa é opcional e só é passado ao app de mapas ao pedir uma rota.

Os testes unitários cobrem ranking, custo no aceite, leitura de ofertas, autorização do turno, conciliação de decisões, expiração e registros duplicados. A revisão da versão também exercitou a interface em Android simulado.

## Evolução do aceite automático

O fluxo atual parte de uma decisão do motoboy na tela. O modo previsto por regras permitiria autorizar previamente as plataformas e definir limites, como lucro mínimo por hora e distância máxima. Uma integração autorizada enviaria apenas a oferta que cumpre essas regras, verificaria o resultado antes de liberar outra decisão e trataria as demais ofertas conforme as permissões escolhidas pelo motoboy.
