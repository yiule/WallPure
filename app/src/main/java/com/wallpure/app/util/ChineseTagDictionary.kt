package com.wallpure.app.util

data class TagSuggestion(
    val zh: String,
    val en: String
)

object ChineseTagDictionary {
    private val entries: List<TagSuggestion> = listOf(
        // 风格与主题
        TagSuggestion("赛博朋克", "cyberpunk"),
        TagSuggestion("极简", "minimalism"),
        TagSuggestion("简约", "minimalism"),
        TagSuggestion("暗黑", "dark"),
        TagSuggestion("黑色", "black"),
        TagSuggestion("抽象", "abstract"),
        TagSuggestion("复古", "retro"),
        TagSuggestion("蒸汽波", "vaporwave"),
        TagSuggestion("霓虹", "neon"),
        TagSuggestion("科幻", "sci-fi"),
        TagSuggestion("奇幻", "fantasy art"),
        TagSuggestion("插画", "illustration"),
        TagSuggestion("数字艺术", "digital art"),
        TagSuggestion("概念艺术", "concept art"),
        TagSuggestion("像素风", "pixel art"),
        TagSuggestion("水彩", "watercolor"),
        TagSuggestion("油画", "oil painting"),
        TagSuggestion("黑白", "monochrome"),
        TagSuggestion("渐变", "gradient"),
        TagSuggestion("几何", "geometry"),
        TagSuggestion("3D", "3d"),
        TagSuggestion("低多边形", "low poly"),
        TagSuggestion("国风", "chinese style"),
        TagSuggestion("古风", "chinese style"),
        TagSuggestion("浮世绘", "ukiyo-e"),
        TagSuggestion("和风", "japan"),
        // 二次元与动漫
        TagSuggestion("二次元", "anime"),
        TagSuggestion("动漫", "anime"),
        TagSuggestion("动漫女孩", "anime girls"),
        TagSuggestion("动漫风景", "anime landscape"),
        TagSuggestion("少女", "anime girls"),
        TagSuggestion("机甲", "mecha"),
        TagSuggestion("高达", "gundam"),
        TagSuggestion("初音未来", "hatsune miku"),
        TagSuggestion("原神", "genshin impact"),
        TagSuggestion("崩坏星穹铁道", "honkai star rail"),
        TagSuggestion("鸣潮", "wuthering waves"),
        TagSuggestion("明日方舟", "arknights"),
        TagSuggestion("碧蓝档案", "blue archive"),
        TagSuggestion("新海诚", "makoto shinkai"),
        TagSuggestion("宫崎骏", "studio ghibli"),
        TagSuggestion("吉卜力", "studio ghibli"),
        TagSuggestion("鬼灭之刃", "kimetsu no yaiba"),
        TagSuggestion("进击的巨人", "shingeki no kyojin"),
        TagSuggestion("EVA", "evangelion"),
        TagSuggestion("新世纪福音战士", "evangelion"),
        TagSuggestion("火影忍者", "naruto"),
        TagSuggestion("海贼王", "one piece"),
        TagSuggestion("咒术回战", "jujutsu kaisen"),
        TagSuggestion("链锯人", "chainsaw man"),
        TagSuggestion("芙莉莲", "sousou no frieren"),
        // 自然与风景
        TagSuggestion("风景", "landscape"),
        TagSuggestion("自然", "nature"),
        TagSuggestion("山水", "mountains"),
        TagSuggestion("雪山", "snowy mountains"),
        TagSuggestion("森林", "forest"),
        TagSuggestion("大海", "ocean"),
        TagSuggestion("海边", "beach"),
        TagSuggestion("海洋", "sea"),
        TagSuggestion("湖泊", "lake"),
        TagSuggestion("瀑布", "waterfall"),
        TagSuggestion("沙漠", "desert"),
        TagSuggestion("草原", "meadow"),
        TagSuggestion("天空", "sky"),
        TagSuggestion("云海", "clouds"),
        TagSuggestion("日落", "sunset"),
        TagSuggestion("日出", "sunrise"),
        TagSuggestion("黄昏", "dusk"),
        TagSuggestion("夜景", "night"),
        TagSuggestion("星空", "stars"),
        TagSuggestion("银河", "milky way"),
        TagSuggestion("月亮", "moon"),
        TagSuggestion("极光", "aurora"),
        TagSuggestion("雨天", "rain"),
        TagSuggestion("下雪", "snow"),
        TagSuggestion("雾", "fog"),
        TagSuggestion("樱花", "cherry blossom"),
        TagSuggestion("花朵", "flowers"),
        TagSuggestion("玫瑰", "rose"),
        TagSuggestion("秋天", "autumn"),
        TagSuggestion("冬天", "winter"),
        TagSuggestion("夏天", "summer"),
        TagSuggestion("春天", "spring"),
        // 太空与宇宙
        TagSuggestion("宇宙", "space"),
        TagSuggestion("太空", "space"),
        TagSuggestion("星球", "planet"),
        TagSuggestion("星云", "nebula"),
        TagSuggestion("宇航员", "astronaut"),
        TagSuggestion("黑洞", "black hole"),
        TagSuggestion("地球", "earth"),
        // 城市与建筑
        TagSuggestion("城市", "cityscape"),
        TagSuggestion("街道", "street"),
        TagSuggestion("建筑", "architecture"),
        TagSuggestion("东京", "tokyo"),
        TagSuggestion("日本", "japan"),
        TagSuggestion("上海", "shanghai"),
        TagSuggestion("香港", "hong kong"),
        TagSuggestion("纽约", "new york"),
        TagSuggestion("教堂", "cathedral"),
        TagSuggestion("城堡", "castle"),
        TagSuggestion("废墟", "ruins"),
        TagSuggestion("室内", "interior"),
        TagSuggestion("咖啡馆", "coffee"),
        TagSuggestion("图书馆", "library"),
        // 汽车与科技
        TagSuggestion("汽车", "car"),
        TagSuggestion("跑车", "sports car"),
        TagSuggestion("摩托车", "motorcycle"),
        TagSuggestion("保时捷", "porsche"),
        TagSuggestion("法拉利", "ferrari"),
        TagSuggestion("兰博基尼", "lamborghini"),
        TagSuggestion("飞机", "aircraft"),
        TagSuggestion("战斗机", "fighter jet"),
        TagSuggestion("机器人", "robot"),
        TagSuggestion("科技", "technology"),
        TagSuggestion("电路", "circuit"),
        TagSuggestion("航天", "spacecraft"),
        // 动物
        TagSuggestion("猫", "cat"),
        TagSuggestion("猫咪", "cat"),
        TagSuggestion("狗", "dog"),
        TagSuggestion("狼", "wolf"),
        TagSuggestion("狐狸", "fox"),
        TagSuggestion("龙", "dragon"),
        TagSuggestion("鸟", "bird"),
        TagSuggestion("鲸鱼", "whale"),
        TagSuggestion("水母", "jellyfish"),
        TagSuggestion("蝴蝶", "butterfly"),
        // 游戏与电影
        TagSuggestion("游戏", "video games"),
        TagSuggestion("艾尔登法环", "elden ring"),
        TagSuggestion("黑神话悟空", "black myth wukong"),
        TagSuggestion("赛博朋克2077", "cyberpunk 2077"),
        TagSuggestion("黑暗之魂", "dark souls"),
        TagSuggestion("巫师3", "the witcher 3"),
        TagSuggestion("荒野大镖客", "red dead redemption 2"),
        TagSuggestion("最终幻想", "final fantasy"),
        TagSuggestion("塞尔达", "the legend of zelda"),
        TagSuggestion("星际大战", "star wars"),
        TagSuggestion("蜘蛛侠", "spider-man"),
        TagSuggestion("蝙蝠侠", "batman"),
        TagSuggestion("武士", "samurai"),
        TagSuggestion("骑士", "knight"),
        TagSuggestion("剑", "sword")
    )

    fun suggest(rawQuery: String, limit: Int = 8): List<TagSuggestion> {
        val token = rawQuery.trim().substringAfterLast(' ').removePrefix("-").removePrefix("+")
        if (token.isEmpty()) return emptyList()
        val hasCjk = token.any { it.code in 0x4E00..0x9FFF }
        if (!hasCjk && token.length < 2) return emptyList()
        val lower = token.lowercase()
        val exact = entries.filter { it.zh.equals(token, ignoreCase = true) || it.en.equals(lower) }
        val partial = entries.filter {
            (it.zh.contains(token, ignoreCase = true) || it.en.contains(lower)) && it !in exact
        }
        return (exact + partial).distinctBy { it.en }.take(limit)
    }

    fun translateIfExact(query: String): String? {
        val trimmed = query.trim()
        return entries.firstOrNull { it.zh.equals(trimmed, ignoreCase = true) }?.en
    }

    fun applySuggestion(currentQuery: String, englishTag: String): String {
        val trimmedEnd = currentQuery.trimEnd()
        val lastSpace = trimmedEnd.lastIndexOf(' ')
        val prefix = if (lastSpace >= 0) trimmedEnd.substring(0, lastSpace + 1) else ""
        val lastToken = if (lastSpace >= 0) trimmedEnd.substring(lastSpace + 1) else trimmedEnd
        val sign = when {
            lastToken.startsWith("-") -> "-"
            lastToken.startsWith("+") -> "+"
            else -> ""
        }
        val formattedTag = if (englishTag.contains(' ')) "\"$englishTag\"" else englishTag
        return "$prefix$sign$formattedTag".trim()
    }
}
