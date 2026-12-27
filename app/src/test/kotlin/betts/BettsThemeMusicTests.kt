package org.jellyfin.androidtv.betts

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaType
import java.util.UUID

class BettsThemeMusicTests : FunSpec({
	test("A show, its seasons and its episodes share one song") {
		val show = UUID.randomUUID()
		fun item(type: BaseItemKind, id: UUID = UUID.randomUUID()) = BaseItemDto(id = id, type = type, mediaType = MediaType.UNKNOWN, seriesId = show)
		themeOwner(item(BaseItemKind.SERIES, show)) shouldBe show
		themeOwner(item(BaseItemKind.SEASON)) shouldBe show
		themeOwner(item(BaseItemKind.EPISODE)) shouldBe show
		themeOwner(item(BaseItemKind.MOVIE)) shouldBe null
	}
})
