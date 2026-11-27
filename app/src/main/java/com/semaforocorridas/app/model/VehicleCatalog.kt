package com.semaforocorridas.app.model

enum class FuelType(
    val displayName: String,
    val consumptionLabel: String,
    val priceLabel: String,
    val defaultMaintenancePerKm: Double
) {
    ETANOL("Etanol", "Consumo médio (km/L)", "Preço comb. (R$/L)", 0.30),
    GASOLINA("Gasolina", "Consumo médio (km/L)", "Preço comb. (R$/L)", 0.30),
    GNV("GNV", "Consumo médio (km/m³)", "Preço GNV (R$/m³)", 0.32),
    DIESEL("Diesel", "Consumo médio (km/L)", "Preço comb. (R$/L)", 0.32),
    ELETRICO("Elétrico", "Autonomia (km/kWh)", "Energia (R$/kWh)", 0.18);

    companion object {
        fun fromDisplayName(name: String?): FuelType {
            return entries.firstOrNull { it.displayName.equals(name?.trim(), ignoreCase = true) }
                ?: ETANOL
        }
    }
}

object VehicleCatalog {
    val modelsByBrand: Map<String, List<String>> = linkedMapOf(
        "Audi" to listOf("A3", "A4", "A5", "Q3", "Q5", "e-tron", "Q8 e-tron", "Outro"),
        "BMW" to listOf("Série 1 (118i/120i)", "Série 3 (320i)", "X1", "X2", "X3", "X4", "X5", "i3", "iX1", "iX3", "Outro"),
        "BYD" to listOf("Dolphin Mini", "Dolphin", "Dolphin Plus", "King", "Song Plus", "Song Pro", "Yuan Plus", "Yuan Pro", "Seal", "Han", "Tan", "Shark", "Outro"),
        "Caoa Chery" to listOf("Tiggo 2", "Tiggo 3x", "Tiggo 5x", "Tiggo 7", "Tiggo 8", "Arrizo 5", "Arrizo 6", "iCar", "QQ", "Outro"),
        "Chevrolet" to listOf("Onix", "Onix Plus", "Prisma", "Joy", "Joy Plus", "Cobalt", "Cruze", "Cruze Sport6", "Spin", "Tracker", "Equinox", "Montana", "Celta", "Classic", "Agile", "Corsa", "Astra", "Vectra", "Sonic", "Bolt", "Outro"),
        "Citroën" to listOf("C3", "C3 Aircross", "Basalt", "C4 Cactus", "C4 Lounge", "Aircross", "Jumpy", "Outro"),
        "Fiat" to listOf("Mobi", "Argo", "Cronos", "Pulse", "Fastback", "Uno", "Palio", "Grand Siena", "Siena", "Strada", "Toro", "Idea", "Linea", "Punto", "Bravo", "Doblò", "Fiorino", "500e", "Outro"),
        "Ford" to listOf("Ka", "Ka Sedan", "Fiesta", "New Fiesta", "Focus", "EcoSport", "Territory", "Fusion", "Bronco Sport", "Ranger", "Mustang Mach-E", "Outro"),
        "GWM" to listOf("Ora 03", "Haval H6", "Haval Jolion", "Tank 300", "Outro"),
        "Honda" to listOf("City Hatch", "City Sedan", "Fit", "HR-V", "WR-V", "Civic", "ZR-V", "CR-V", "Accord", "Outro"),
        "Hyundai" to listOf("HB20", "HB20S", "HB20X", "Creta", "Tucson", "ix35", "Santa Fe", "Azera", "Elantra", "i30", "Kona", "Ioniq", "Outro"),
        "JAC" to listOf("E-JS1", "E-JS4", "E-J7", "T40", "T50", "T60", "T80", "J3", "Outro"),
        "Jeep" to listOf("Renegade", "Compass", "Commander", "Grand Cherokee", "Wrangler", "Outro"),
        "Kia" to listOf("Picanto", "Rio", "Cerato", "Soul", "Sportage", "Stonic", "Niro", "Sorento", "Seltos", "EV5", "Outro"),
        "Land Rover" to listOf("Discovery Sport", "Range Rover Evoque", "Velar", "Defender", "Outro"),
        "Mercedes-Benz" to listOf("Classe A", "Classe C (C180/C200)", "CLA", "GLA", "GLB", "GLC", "EQA", "EQB", "Outro"),
        "Mini" to listOf("Cooper", "Cooper S", "Countryman", "Outro"),
        "Mitsubishi" to listOf("Lancer", "ASX", "Outlander", "Eclipse Cross", "Pajero", "L200 Triton", "Outro"),
        "Neta / Seres / Zeekr" to listOf("Neta Aya", "Neta X", "Seres 3", "Seres 5", "Zeekr 001", "Zeekr X", "Outro"),
        "Nissan" to listOf("Versa", "V-Drive", "March", "Kicks", "Sentra", "Leaf", "Tiida", "Livina", "Frontier", "Outro"),
        "Omoda / Jaecoo" to listOf("Omoda 5", "Omoda E5", "Jaecoo 7", "Outro"),
        "Peugeot" to listOf("208", "2008", "3008", "308", "408", "e-208", "e-2008", "Partner", "Outro"),
        "Renault" to listOf("Kwid", "Kwid E-Tech", "Sandero", "Logan", "Stepway", "Kardian", "Duster", "Oroch", "Captur", "Megane E-Tech", "Fluence", "Symbol", "Clio", "Outro"),
        "Subaru" to listOf("Impreza", "XV", "Forester", "Outback", "Outro"),
        "Suzuki" to listOf("Swift", "S-Cross", "Vitara", "Jimny", "SX4", "Outro"),
        "Toyota" to listOf("Yaris Hatch", "Yaris Sedan", "Corolla", "Corolla Cross", "Etios Hatch", "Etios Sedan", "Hilux", "SW4", "RAV4", "Prius", "Camry", "Outro"),
        "Volkswagen" to listOf("Polo", "Polo Track", "Virtus", "Voyage", "Gol", "Fox", "SpaceFox", "Up!", "T-Cross", "Nivus", "Taos", "Tiguan", "Jetta", "Passat", "Saveiro", "Amarok", "ID.4", "Outro"),
        "Volvo" to listOf("EX30", "XC40", "C40", "XC60", "XC90", "S60", "Outro"),
        "Outra Marca" to listOf("Outro")
    )

    val brands: List<String> = modelsByBrand.keys.toList()

    fun modelsFor(brand: String): List<String> {
        return modelsByBrand[brand] ?: listOf("Outro")
    }
}
