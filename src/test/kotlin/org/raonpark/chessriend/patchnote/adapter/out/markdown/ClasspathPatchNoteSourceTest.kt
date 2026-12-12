package org.raonpark.chessriend.patchnote.adapter.out.markdown

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotStartWith
import org.raonpark.chessriend.patchnote.domain.PatchVersion
import java.io.File

/**
 * 실제 패치 노트 글(docs/patch-notes → classpath:patch-notes/) 전체를 읽는다.
 * 새 글의 front matter 가 틀렸거나 버전이 겹치면 여기서 실패한다 — 배포 전에 잡기 위한 테스트.
 */
class ClasspathPatchNoteSourceTest : DescribeSpec({

    val notes = ClasspathPatchNoteSource().findAll()

    describe("실제 패치 노트 글") {
        it("모두 형식에 맞게 읽힌다 (형식 오류·버전 중복이면 findAll 에서 예외)") {
            notes.shouldNotBeEmpty()
        }

        it("이미 낸 버전이 들어 있다") {
            notes.map { it.version } shouldContainAll listOf("1.0.0", "1.1.0", "1.2.0", "1.2.1", "1.3.0").map(PatchVersion::parse)
        }

        it("본문에 옛 머리(# 제목, front matter)가 남아 있지 않다") {
            notes.forEach { note ->
                note.content shouldNotStartWith "---"
                note.content shouldNotStartWith "# "
            }
        }

        it("굵게(**)가 기호와 한글 사이에서 끊기지 않는다 — 「**보기 →**를」은 굵게가 안 되고 별표가 그대로 보인다") {
            val broken = notes.flatMap { note ->
                note.content.lines().filter(::hasBrokenBold).map { "v${note.version}: $it" }
            }
            broken shouldBe emptyList()
        }

        it("docs/patch-notes 의 날짜 글이 하나도 빠짐없이 리소스로 복사됐다 (TEMPLATE·EXAMPLES·GLOSSARY 는 빼고)") {
            val docs = File("docs/patch-notes").listFiles { f -> f.name.matches(Regex("""\d{4}-\d{2}-\d{2}_.+\.md""")) }
            notes.size shouldBe requireNotNull(docs).size
        }
    }

    describe("hasBrokenBold") {
        it("닫는 ** 앞이 기호이고 뒤에 조사가 붙으면 끊긴다") {
            hasBrokenBold("- **원본 게임에서 보기 →**를 누르면") shouldBe true
            hasBrokenBold("이름은 **「Italian Game」**이에요.") shouldBe true
        }

        it("여는 ** 앞에 글자가 붙고 뒤가 기호면 끊긴다") {
            hasBrokenBold("버튼을**「다시 풀기」** 로 바꿨어요.") shouldBe true
        }

        it("띄어 쓰거나 기호가 안쪽에 없으면 괜찮다") {
            hasBrokenBold("- **원본 게임에서 보기 →** 버튼을 누르면") shouldBe false
            hasBrokenBold("**확인 사항**: 이미 가져온 게임도") shouldBe false
            hasBrokenBold("없음 ⇒ **있음** (**경기 정보** 탭)") shouldBe false
            hasBrokenBold("- **다음 퍼즐**, **다시 풀기**") shouldBe false
            hasBrokenBold("**Italian Game** 하나 아래에") shouldBe false
        }

        it("코드 안의 별표는 세지 않는다") {
            hasBrokenBold("`**→**를` 처럼 쓰면 안 돼요") shouldBe false
        }
    }
})

/**
 * CommonMark 는 `**` 앞뒤 글자로 여닫음을 정한다. 닫는 `**` 앞이 기호(→ 」 ) 등)인데 바로 뒤에 글자(를·이에요)가 붙으면
 * 닫히지 않는다. 여는 `**` 도 앞에 글자가 붙고 뒤가 기호면 열리지 않는다. 한국어는 조사를 붙여 써서 이 경우가 잦다.
 * 고치는 법: 그 사이를 띄우거나(「**보기 →** 버튼을」) 기호를 굵게 밖으로 뺀다.
 */
private fun hasBrokenBold(line: String): Boolean {
    val text = line.replace(Regex("`[^`]*`"), "c") // 코드 안의 별표는 굵게가 아니다
    val marks = Regex("""(?<!\*)\*\*(?!\*)""").findAll(text).map { it.range.first }.toList()
    fun isSymbol(c: Char?) = c != null && !c.isLetterOrDigit() && !c.isWhitespace()
    fun isWord(c: Char?) = c != null && c.isLetterOrDigit()
    return marks.withIndex().any { (order, at) ->
        val before = text.getOrNull(at - 1)
        val after = text.getOrNull(at + 2)
        if (order % 2 == 0) isWord(before) && isSymbol(after) else isSymbol(before) && isWord(after)
    }
}
