# Semáforo de Corridas (Android — Uber & 99)

Aplicativo Android (Kotlin) em modo **somente leitura** que lê os cards de oferta do **Uber Motorista** e da **99 Motorista** via `AccessibilityService`, calcula suas métricas localmente em menos de **1 segundo** e exibe um card flutuante (Verde / Amarelo / Vermelho) sem bloquear o toque nos botões de aceitar ou recusar.

## Novidades desta versão (v1.1.0)

1. **Seletor rápido de aplicativo ativo:** escolha entre **Uber**, **99** ou **Ambos** direto no topo da tela.
2. **Seção "Meu Carro e Sugestão de Métricas":** selecione a **Marca**, o **Modelo**, o **Combustível** (Etanol, Gasolina, GNV, Diesel ou Elétrico), informe o **Consumo médio** e o **Preço do combustível**, e toque em **Calcular Sugestão de R$/km e R$/h**. O app calcula automaticamente os custos e preenche as sugestões de **R$/km** e **R$/hora**, mantendo todos os campos editáveis.

## Como compilar e instalar no seu Android

1. Extraia este arquivo `.zip` em uma pasta no seu computador.
2. Abra o **Android Studio** (Ladybug ou mais recente) e clique em **Open**, apontando para a pasta `SemaforoCorridas`.
3. Aguarde o Gradle sincronizar.
4. Conecte seu celular Android via cabo USB com a **Depuração USB** ativada (ou gere o APK em **Build > Build Bundle(s) / APK(s) > Build APK(s)** e instale no celular).
5. Abra o app, selecione o aplicativo ativo (**Uber**, **99** ou **Ambos**), configure seu carro, ative as permissões de **Janela flutuante** e **Acessibilidade** e use os botões de simulação para testar.
