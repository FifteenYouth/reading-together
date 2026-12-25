package com.readingtogether.reader.reader.parser

import com.readingtogether.reader.data.BookItem

/**
 * 内置精排示例文档：
 * 让用户在尚未导入自己的 EPUB 之前，打开《悉达多》就能立即体验：
 * 1. 微信读书式行内圆形「注」徽标 + 锚定毛玻璃气泡注释
 * 2. 微信读书式章首引言 / 书信 / 诗句文楷排版 + 右对齐落款
 * 3. 多页流畅翻页（覆盖 / 平移 / 滚动）
 */
object BuiltinDemoBooks {

    private fun p(text: String, vararg notes: Pair<String, String>): ReaderBlock.Paragraph {
        var current = text
        val fns = mutableListOf<InlineFootnote>()
        for ((idx, pair) in notes.withIndex()) {
            val (anchorToken, explanation) = pair
            val pos = current.indexOf(anchorToken)
            if (pos >= 0) {
                current = current.replaceFirst(anchorToken, FOOTNOTE_PLACEHOLDER_CHAR.toString())
                fns.add(
                    InlineFootnote(
                        id = "demo_${text.hashCode()}_$idx",
                        charOffset = pos,
                        content = explanation
                    )
                )
            }
        }
        fns.sortBy { it.charOffset }
        return ReaderBlock.Paragraph(current, fns)
    }

    private fun q(text: String): ReaderBlock.QuoteBlock = ReaderBlock.QuoteBlock(text)
    private fun attr(text: String): ReaderBlock.AttributionBlock = ReaderBlock.AttributionBlock(text)

    fun documentFor(book: BookItem): ReaderDocument {
        val chapters = if (book.id == "siddhartha") siddharthaChapters() else genericSampleChapters(book)
        return ReaderDocument(
            bookId = book.id,
            title = book.title,
            author = book.author,
            chapters = chapters,
            epubFilePath = null
        )
    }

    private fun siddharthaChapters(): List<ParsedChapter> {
        val ch1Blocks = listOf(
            ReaderBlock.ChapterTitle("第一卷 · 婆罗门之子"),
            q("智慧是无法传授的。一个智者想要传授的智慧，听起来往往像是一派胡言。知识可以传授，智慧却不能；人们可以找到它，可以奉行它，却无法用言语教会别人。"),
            attr("——赫尔曼·黑塞，《致一位年轻读者的信》"),
            p(
                "在屋舍的阴影里，在阳光照拂的河畔船坞旁，在娑罗树林与无花果树的浓荫下，英俊的婆罗门之子[N1]悉达多与他的挚友、同样出身婆罗门世家的乔文达一同长大。阳光晒黑了他轻盈的肩头，照亮了他黑亮的眼睛；他在河边沐浴、行圣洁的祭祀时，心中已经升起一种难以平息的渴望。",
                "[N1]" to "婆罗门（Brahman）：古印度四大种姓之首，世袭祭司与学者阶层，掌管经典诵习、祭祀仪式与精神教育。"
            ),
            p(
                "他已学会如何无声地颂念“唵”[N2]这个神圣的音节，懂得将气沉入丹田，又如何以静默的冥想将灵魂送往宇宙的深处。父亲欣慰地注视着他，认为这孩子终将成为一名伟大的学者与祭司，在婆罗门的光荣里安然度过一生。",
                "[N2]" to "唵（Om）：印度宗教中最神圣的音节与咒语，被视为宇宙诞生的原始音声，常在冥想与诵经的起首低吟。"
            ),
            p(
                "然而悉达多自己却并不快乐。他心里有一道裂痕，像黎明前尚未散尽的薄雾。他看见父亲日复一日地净身、献祭，看见智者们滔滔不绝地辩论《奥义书》[N3]的微言大义，却觉得他们早已把所有真正活生生的东西，都妥帖地锁进了羊皮卷里。",
                "[N3]" to "《奥义书》（Upanishads）：古印度吠陀经典的哲学部分，主要探讨宇宙本体“梵”与个体灵魂“阿特曼”的同一关系。"
            ),
            p(
                "“阿特曼[N4]究竟在哪里？”他常常在榕树下独自发问，“它既不在祭坛的火焰里，也不在父亲熟悉的辞章里。若我不亲手触碰它，即使读完世间全部经卷，灵魂依然会在黑夜里干渴。”",
                "[N4]" to "阿特曼（Atman）：梵语中指“真我”或“灵魂”。悉达多所追寻的，便是剥离表象欲望后那个恒常不灭的自我。"
            ),
            p(
                "那天黄昏，三个消瘦的沙门[N5]赤足走过城门，他们只披着发黄的破布，双目平静得如同深秋的井水。悉达多倚在庭院的石柱边凝望他们离开的背影，直到晚风把尘埃轻轻吹平，他才转过身，对乔文达轻声说：“明天清晨，我便随他们去。”",
                "[N5]" to "沙门（Shramana）：古印度指离开世俗家庭、舍弃财产与仪式、以苦行和禅修求索解脱的云游修行者。"
            ),
            p(
                "那一夜，父亲没有立刻答应。悉达多便静静站立在庭院的门廊下，双臂环抱，目光越过庭院里沉睡的茉莉与石阶，一直望进无声的星光之中。夜露沾湿了他的发梢，远处的恒河传来低沉的回响。天色微白时，父亲推开木门，看见儿子依然笔直地站在原地，终于在叹息里垂下了眼睛。"
            ),
            p(
                "父亲伸手抚过儿子的肩膀，说：“你去林中做沙门吧。若你在林中寻得幸福，便回来教我；若你寻得幻灭，也回来，我们仍旧一起向诸神献祭。现在，去吻别你的母亲，告诉她你要去哪里。”"
            ),
            p(
                "悉达多迈出家门时，晨雾正沿着河堤缓缓退去。乔文达已站在路口等他，脚边是两只简单的布囊。两个年轻人相视一笑，没有再回头看那座熟悉的高墙。在他们身后，第一缕金色的晨光正越过树梢，照亮了庭院里刚刚盛开的睡莲。"
            )
        )

        val ch2Blocks = listOf(
            ReaderBlock.ChapterTitle("第二卷 · 河边的石阶与摆渡人"),
            q("我亲爱的朋友，如果你愿意听一听河水的声音，就会明白时间并不存在。河水同时存在于源头、瀑布、渡口与大海，对它而言，只有当下，没有曾经，也没有将要发生的阴影。"),
            attr("——瓦苏德瓦在渡口草屋里的低语"),
            p(
                "许多年以后，悉达多早已告别了繁华的城池、温柔的迦摩罗以及令人疲倦的商贾账簿。他来到那条曾载他渡向对岸的大河边，在一株宽阔的菩提树下久久凝望浑浊却又明亮的水面，忽然听见了从前从未听懂的笑声。"
            ),
            p(
                "摆渡人瓦苏德瓦收留了他。他们同住在一间由竹片与茅草搭成的小屋里，清晨一起撑船送朝圣者过河，黄昏便坐在木阶上倾听水流拍打船帮的声音。瓦苏德瓦很少谈论大道理，他总是把每一句话都留给风与水去说完。"
            ),
            p(
                "某日傍晚，河雾四起，悉达多在旧木箱底部翻出几页泛黄的书信。那是早年乔文达在云游前留给他的告别短笺，墨迹早已晕开，纸边带着潮湿的草木气息："
            ),
            q("愿你在漫长的旅途中不必急于抵达。我仍沿着既定的道路前行，守着灯火与经卷，而你却像一阵自由的风，去向连地图也未曾标注的旷野。若有一日我们再度相遇，愿彼此眼中依然保留少年时望见晨星的清亮。"),
            attr("——乔文达，写于雨季前夕"),
            p(
                "悉达多将信纸轻轻折好，放回竹匣之中。他忽然觉得，世上最动人的重逢并不是站在原地彼此辨认，而是各自穿过漫长的迷雾后，终于学会了倾听同一条河水的千种声部[N1]——悲泣与欢笑、渴望与舍弃，都在这一刻汇成圆满的“唵”。",
                "[N1]" to "千种声部：黑塞在《悉达多》高潮处以交响乐般的意象描绘河水，象征万物在接纳与统合中达成最终的和解。"
            ),
            p(
                "夜色深沉下来，瓦苏德瓦点起屋内那盏小小的油灯。火光透过纸窗洒在河面上，拉出一条柔软而微晃的金色细线。远处传来一声模糊的舟歌，很快又沉入了星光与流水的寂静里。"
            )
        )

        val ch3Blocks = listOf(
            ReaderBlock.ChapterTitle("第三卷 · 听见时间的回声"),
            q("世间一切事物都值得我们用温柔的目光去看待；石头里有神性，落叶里有呼吸，每一次迟疑与跌倒，都只是归途上必经的弯道。"),
            attr("——读后手记 · 摘自《灯页》示范卷"),
            p(
                "雨季过去，河岸上的芦苇重新抽出了柔软的白穗。悉达多独自坐在旧石阶上，看见水中倒映着自己两鬓新生的霜白。他没有感到哀伤，反而像认出了一位久别重逢的老友，对着水面微微点了点头。"
            ),
            p(
                "如今他已能够从过客的眉眼间辨认出自己年轻时的影子：有人急于求索，有人沉溺留恋，也有人在无声的痛苦里徘徊不前。他不再急着去劝解他们，只是安静地划动船桨，让船身稳稳地切开波纹，把每个人平安送往属于他们自己的彼岸[N1]。",
                "[N1]" to "彼岸：在东方哲学语境中，常指超越烦恼与执念的精神境界；在本书结尾，它同时回归为河对岸真实的尘世人间。"
            ),
            p(
                "某一天，白发苍苍的乔文达再次渡河。他凝视着眼前这位平静的摆渡人，在短暂的沉默之后，终于认出了自己少年时代曾经挚爱的朋友。阳光透过树叶斑驳地落在两人肩头，河风轻轻翻动了岸边无名的小花。"
            ),
            p(
                "你可以轻触页面中间唤起 macOS 毛玻璃阅读设置栏，尝试切换「宣纸 / 雾白 / 松烟 / 纯墨」四种纸色、独立调节正文与引言字体（正楷 / 仿宋 / 宋体），或体验「仿真 / 覆盖 / 平移 / 滚动」四种翻页手感；也可以随时在书架页右上角点击「导入」，打开你手机里的真实 EPUB 或 TXT 电子书。"
            )
        )

        return listOf(
            ParsedChapter(0, "第一卷 · 婆罗门之子", ch1Blocks, ch1Blocks.sumOf { blockLen(it) }),
            ParsedChapter(1, "第二卷 · 河边的石阶与摆渡人", ch2Blocks, ch2Blocks.sumOf { blockLen(it) }),
            ParsedChapter(2, "第三卷 · 听见时间的回声", ch3Blocks, ch3Blocks.sumOf { blockLen(it) })
        )
    }

    private fun genericSampleChapters(book: BookItem): List<ParsedChapter> {
        val ch1 = listOf(
            ReaderBlock.ChapterTitle("第一卷 · 序曲与初见"),
            q(book.intro),
            attr("——${book.author}，《${book.title}》导读"),
            p(
                "这是一份用于预览「灯页」原生 Canvas 排版引擎的示范章节[N1]。你可以在页面正中轻触唤起毛玻璃控制栏，自由切换正文字体、引言字体（正楷 / 仿宋 / 宋体）、字号、行距、四种护眼纸色与「仿真 / 覆盖 / 平移 / 滚动」翻页动画。",
                "[N1]" to "示例说明：在书架页点击「导入」即可选取你手机中的真实 EPUB 或 TXT 电子书，引擎会自动提取封面、目录、行内注释与引言楷体排版。"
            ),
            p(
                "真正的阅读器应当像一盏温润的纸灯：当你的目光落在文字上时，所有的界面、按钮与修饰都悄然隐去，只留下恰到好处的字距、克制的行高、避头尾的中文禁则，以及如纸页般自然顺滑的呼吸感。"
            ),
            p(
                "在《${book.title}》的世界里，${book.author}以细腻而节制的笔触，带领读者重新打量那些容易被匆忙日常淹没的微光。你可以试着轻点本段末尾的圆形注释徽标[N2]，感受无需跳转到章末的锚定毛玻璃气泡体验。",
                "[N2]" to "注释规范：灯页自动支持 EPUB 3 noteref、多看 duokan-footnote（含图标型脚注）与传统 HTML 尾注，统一转化为行内圆形「注」徽标。"
            ),
            p(
                "当你读到书中的书信、引言、题词或诗歌时，解析器会自动识别并采用独立于正文字体的正楷或仿宋排版，让引文与叙述之间形成如精装纸书般的层次呼吸。"
            )
        )
        val ch2 = listOf(
            ReaderBlock.ChapterTitle("第二卷 · 慢慢读完一页"),
            q("好书像一扇朝南的窗子，在阴沉的下午，依然愿意把一丝微弱而诚恳的天光让给坐在桌前的人。"),
            attr("——灯页排版手记"),
            p(
                "当前阅读进度、纸色偏好、字号与翻页模式都会自动保存至本地。下一次打开本书时，引擎会准确回到你上次离开的那一行，即便你临时更换了字号或行距，也不会弄丢阅读位置。"
            ),
            p(
                "下一阶段（阶段 3），我们还将在此自研排版引擎之上接入高精度长按划线、想法评论、共读好友叠加划线层与防剧透遮罩。"
            )
        )
        return listOf(
            ParsedChapter(0, "第一卷 · 序曲与初见", ch1, ch1.sumOf { blockLen(it) }),
            ParsedChapter(1, "第二卷 · 慢慢读完一页", ch2, ch2.sumOf { blockLen(it) })
        )
    }

    private fun blockLen(block: ReaderBlock): Int = when (block) {
        is ReaderBlock.ChapterTitle -> block.title.length
        is ReaderBlock.Paragraph -> block.text.length
        is ReaderBlock.QuoteBlock -> block.text.length
        is ReaderBlock.AttributionBlock -> block.text.length
        is ReaderBlock.ImageBlock -> 1
        ReaderBlock.Divider -> 0
    }
}
