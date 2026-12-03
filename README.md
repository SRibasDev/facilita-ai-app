# FacilitaAi

App Android para comparar ofertas de entrega por lucro estimado por hora. Há turnos de simulação e turnos por notificações. Os dados de cada modo ficam separados no aparelho.

## Experimentar

1. Abra **Início** e toque em **Iniciar turno**. O aplicativo gera três ofertas com prazo de validade.
2. Compare o lucro por hora, confirme o aceite e conclua a entrega. O custo estimado é guardado no aceite. Abra **Ganhos** para conferir receita, custo e distância.
3. Em **Ajustes**, altere os custos da moto ou selecione **Falha no aceite**, **Resultado incerto** ou **Encaminhamento manual**. Salve e teste o próximo aceite.
4. Para comparar com uma oferta sem duração, habilite **Incluir oferta incompleta**, salve e toque em **Gerar novas ofertas**.

5. Ao concluir, informe opcionalmente o bairro e a cidade. **Mapa** agrupa os ganhos por região e horário e abre a região no app de mapas.

## Turno por notificações

Em **Ajustes**, selecione os apps de entrega, salve e autorize o acesso a notificações do Android. Em **Início**, escolha **Iniciar por notificações**. O leitor só considera os apps oficiais selecionados durante esse turno. O conteúdo da notificação é interpretado no aparelho e os dados reconhecidos da oferta são guardados com uma janela local de dois minutos. [NotificationListenerService](https://developer.android.com/reference/android/service/notification/NotificationListenerService)

Ative **Usar ações das notificações** quando a plataforma permitir essa forma de integração. Depois de confirmar **Aceitar** ou **Recusar**, o app usa a ação correspondente quando ela está exposta na própria oferta. **Abrir** leva ao app de origem para decidir ou conferir o resultado. A confirmação manual libera as demais ações do turno. A disponibilidade desse fluxo depende das notificações recebidas de cada plataforma. [Ações de notificação no Android](https://developer.android.com/reference/android/app/Notification.Action)

Em **Ajustes**, ative **Alerta sonoro** para receber um toque curto em ofertas reconhecidas. **Cartão flutuante** mostra o valor quando o FacilitaAi está em segundo plano e depende da autorização de sobreposição. Os botões de teste permitem conferir esses controles no aparelho.

O endereço de casa é opcional em **Ajustes**. Use **Navegar para casa** em **Mapa** ou **Navegar para entrega** durante uma entrega ativa. As rotas são abertas no app de mapas do aparelho quando o usuário solicita.

## Como funcionaria o aceite automático

O motoboy ativaria o modo automático durante o turno, escolheria as plataformas autorizadas e definiria limites como lucro mínimo por hora e distância máxima. Ele também poderia ativar separadamente a recusa automática de outras ofertas e desligar cada opção a qualquer momento.

1. **Receber e comparar.** Um adaptador por plataforma receberia as ofertas por uma integração autorizada. Ele padronizaria o identificador, o valor, a distância, o tempo estimado e a validade. O motor descontaria combustível e manutenção e compararia o lucro estimado por hora. Ofertas com dados insuficientes ficariam para revisão manual.
2. **Reservar e enviar o aceite.** Se a melhor oferta atender às regras e houver disponibilidade no turno, o app registraria uma única tentativa de aceite antes de enviá-la. O adaptador usaria uma API oficial ou uma ação oferecida pela própria plataforma, quando ela der suporte à automação. A reserva local bloquearia tentativas simultâneas. Quando a integração aceitar uma chave de idempotência, a mesma chave identificaria a tentativa para evitar duplicatas.
3. **Confirmar pela plataforma.** A entrega só passaria a ativa após a confirmação externa do aceite daquela oferta. Se a resposta for inconclusiva, o app consultaria o estado ou pediria que o motoboy verificasse o resultado. Um novo aceite ficaria bloqueado até resolver a pendência.
4. **Tratar as demais ofertas.** Depois da confirmação, o app reavaliaria as ofertas restantes. Se o motoboy tiver autorizado a recusa automática e a plataforma oferecer uma ação suportada, o adaptador enviaria a recusa. Nos demais casos, o app poderia ocultar as sugestões da própria tela. Qualquer pausa de plataforma exigiria autorização e suporte específicos.

O modo automático por regras descrito nesta seção depende da validação das integrações de cada plataforma. Na versão de teste, o motoboy decide e confirma cada aceite ou recusa na tela.

## Compilar e testar

Abra o projeto no Android Studio com JDK 17 ou superior e Android SDK 35. O APK de depuração roda a partir do Android 8 (API 26).

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

O APK gerado fica em `app/build/outputs/apk/debug/app-debug.apk`. Os testes exercitam ranking, preservação do custo no aceite, leitura de ofertas, autorização do turno, conciliação de ações, expiração e conclusão idempotente.

## Decisões de implementação

- Kotlin e Jetpack Compose com quatro abas. O DataStore grava as mudanças de turno, a reserva da decisão e o histórico em transações locais.
- O cálculo usa o custo do combustível por km mais a reserva de manutenção. O arredondamento ocorre na exibição. Com R$ 6,20/L, 35 km/L e R$ 0,15/km de manutenção, a primeira oferta iFood dá R$ 16,80 de lucro variável estimado e R$ 45,82/h.
- O leitor de ofertas é experimental. A confirmação de compatibilidade com as contas reais de entregadores requer testes nas plataformas selecionadas.
