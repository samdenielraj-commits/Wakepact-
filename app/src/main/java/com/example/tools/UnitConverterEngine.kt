package com.example.tools

enum class UnitCategory(
    val id: String,
    val label: String,
    val note: String? = null,
) {
    LENGTH("length", "Length"),
    WEIGHT("weight", "Weight"),
    TEMPERATURE("temperature", "Temp"),
    AREA("area", "Area"),
    VOLUME("volume", "Volume"),
    SPEED("speed", "Speed"),
    DATA("data", "Data", note = "Binary 1024-byte steps (1 KB = 1,024 B)"),
}

data class UnitDef(
    val id: String,
    val symbol: String,
    val name: String,
    val toBaseFactor: Double = 1.0, // Used for linear categories
)

object UnitConverterEngine {

    val unitsByCategory: Map<UnitCategory, List<UnitDef>> = mapOf(
        UnitCategory.LENGTH to listOf(
            UnitDef("mm", "mm", "Millimeter", 0.001),
            UnitDef("cm", "cm", "Centimeter", 0.01),
            UnitDef("m", "m", "Meter", 1.0),
            UnitDef("km", "km", "Kilometer", 1000.0),
            UnitDef("in", "in", "Inch", 0.0254),
            UnitDef("ft", "ft", "Foot", 0.3048),
            UnitDef("yd", "yd", "Yard", 0.9144),
            UnitDef("mi", "mi", "Mile", 1609.344),
        ),
        UnitCategory.WEIGHT to listOf(
            UnitDef("mg", "mg", "Milligram", 0.000001),
            UnitDef("g", "g", "Gram", 0.001),
            UnitDef("kg", "kg", "Kilogram", 1.0),
            UnitDef("t", "t", "Metric Ton", 1000.0),
            UnitDef("oz", "oz", "Ounce", 0.028349523125),
            UnitDef("lb", "lb", "Pound", 0.45359237),
            UnitDef("st", "st", "Stone", 6.35029318),
        ),
        UnitCategory.TEMPERATURE to listOf(
            UnitDef("c", "°C", "Celsius"),
            UnitDef("f", "°F", "Fahrenheit"),
            UnitDef("k", "K", "Kelvin"),
        ),
        UnitCategory.AREA to listOf(
            UnitDef("mm2", "mm²", "Sq Millimeter", 0.000001),
            UnitDef("cm2", "cm²", "Sq Centimeter", 0.0001),
            UnitDef("m2", "m²", "Sq Meter", 1.0),
            UnitDef("ha", "ha", "Hectare", 10_000.0),
            UnitDef("km2", "km²", "Sq Kilometer", 1_000_000.0),
            UnitDef("in2", "in²", "Sq Inch", 0.00064516),
            UnitDef("ft2", "ft²", "Sq Foot", 0.09290304),
            UnitDef("acre", "ac", "Acre", 4046.8564224),
            UnitDef("mi2", "mi²", "Sq Mile", 2_589_988.110336),
        ),
        UnitCategory.VOLUME to listOf(
            UnitDef("ml", "mL", "Milliliter", 0.001),
            UnitDef("l", "L", "Liter", 1.0),
            UnitDef("m3", "m³", "Cubic Meter", 1000.0),
            UnitDef("tsp", "tsp", "US Teaspoon", 0.00492892159375),
            UnitDef("tbsp", "tbsp", "US Tablespoon", 0.01478676478125),
            UnitDef("floz", "fl oz", "US Fluid Ounce", 0.0295735295625),
            UnitDef("cup", "cup", "US Cup", 0.2365882365),
            UnitDef("pt", "pt", "US Pint", 0.473176473),
            UnitDef("gal", "gal", "US Gallon", 3.785411784),
        ),
        UnitCategory.SPEED to listOf(
            UnitDef("ms", "m/s", "Meters/sec", 1.0),
            UnitDef("kmh", "km/h", "Kilometers/hr", 1.0 / 3.6),
            UnitDef("mph", "mph", "Miles/hr", 0.44704),
            UnitDef("fts", "ft/s", "Feet/sec", 0.3048),
            UnitDef("kn", "kn", "Knots", 0.514444444444),
        ),
        UnitCategory.DATA to listOf(
            UnitDef("b", "B", "Bytes", 1.0),
            UnitDef("kb", "KB", "Kilobytes", 1024.0),
            UnitDef("mb", "MB", "Megabytes", 1024.0 * 1024.0),
            UnitDef("gb", "GB", "Gigabytes", 1024.0 * 1024.0 * 1024.0),
            UnitDef("tb", "TB", "Terabytes", 1024.0 * 1024.0 * 1024.0 * 1024.0),
        ),
    )

    fun defaultPair(category: UnitCategory): Pair<UnitDef, UnitDef> = when (category) {
        UnitCategory.LENGTH -> find(category, "km") to find(category, "mi")
        UnitCategory.WEIGHT -> find(category, "kg") to find(category, "lb")
        UnitCategory.TEMPERATURE -> find(category, "c") to find(category, "f")
        UnitCategory.AREA -> find(category, "m2") to find(category, "ft2")
        UnitCategory.VOLUME -> find(category, "l") to find(category, "gal")
        UnitCategory.SPEED -> find(category, "kmh") to find(category, "mph")
        UnitCategory.DATA -> find(category, "gb") to find(category, "mb")
    }

    private fun find(category: UnitCategory, id: String): UnitDef {
        val list = unitsByCategory.getValue(category)
        return list.firstOrNull { it.id == id } ?: list.first()
    }

    fun convert(category: UnitCategory, value: Double, from: UnitDef, to: UnitDef): Double {
        if (from.id == to.id) return value
        return if (category == UnitCategory.TEMPERATURE) {
            val celsius = when (from.id) {
                "c" -> value
                "f" -> (value - 32.0) * 5.0 / 9.0
                "k" -> value - 273.15
                else -> value
            }
            when (to.id) {
                "c" -> celsius
                "f" -> (celsius * 9.0 / 5.0) + 32.0
                "k" -> celsius + 273.15
                else -> celsius
            }
        } else {
            val baseValue = value * from.toBaseFactor
            baseValue / to.toBaseFactor
        }
    }

    fun formatValue(value: Double): String {
        return ExpressionEvaluator.formatNumber(value)
    }
}
