# FacilitaAi

Prova de conceito Android para testar a comparação de ofertas de entrega. O aplicativo usa ofertas fictícias de iFood, 99Food e Uber. Os turnos, os ajustes e as entregas são gravados no aparelho.

## Experimentar

1. Abra **Início** e toque em **Iniciar turno**. O aplicativo gera três ofertas com prazo de validade.
2. Compare o lucro por hora, confirme o aceite de uma oferta e conclua a entrega. Abra **Ganhos** para conferir o valor, o custo estimado e a distância.
3. Em **Ajustes**, altere os custos da moto ou selecione **Falha no aceite**, **Resultado incerto** ou **Encaminhamento manual**. Salve e teste o próximo aceite.
4. Para comparar com uma oferta sem duração, habilite **Incluir oferta incompleta**, salve e toque em **Gerar novas ofertas**.

Um resultado incerto ou um encaminhamento exige que você informe o desfecho antes de outro aceite. A recusa e o encaminhamento funcionam dentro da simulação.

## Compilar e testar

Abra o projeto no Android Studio com JDK 17 ou superior e Android SDK 35. O APK de depuração roda a partir do Android 8 (API 26).

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

O APK gerado fica em `app/build/outputs/apk/debug/app-debug.apk`. Os testes exercitam ordenação, alteração de custos, dados incompletos, recusa, falha, expiração, encaminhamento, concorrência, retomada de um aceite interrompido e conclusão idempotente.

## Decisões de implementação

- Kotlin e Jetpack Compose com três abas. O DataStore grava as mudanças de turno, a reserva do aceite e o histórico em transações locais.
- O cálculo usa o custo do combustível por km mais a reserva de manutenção. O arredondamento ocorre na exibição. Com R$ 6,20/L, 35 km/L e R$ 0,15/km de manutenção, a primeira oferta iFood dá R$ 16,80 de lucro variável estimado e R$ 45,82/h.
- O protótipo usa somente o adaptador simulado e funciona sem solicitar permissões ao usuário. Notificações, sobreposição, voz, mapa e integrações reais ficam para fases posteriores, conforme o escopo e a validação descritos no plano.
