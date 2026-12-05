package me.azraftaohid.snapnote.core.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "snaps",
    indices = [
        Index(value = ["createdAtMillis"]),
        Index(value = ["pendingDeleteAtMillis"]),
    ],
)
data class SnapEntity(
    @PrimaryKey
    val id: String,
    val baseFile: String,
    val renderFile: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val galleryUri: String?,
    val width: Int,
    val height: Int,
    val caption: String,
    val pendingDeleteAtMillis: Long?,
)

@Entity(
    tableName = "text_overlays",
    foreignKeys = [
        ForeignKey(
            entity = SnapEntity::class,
            parentColumns = ["id"],
            childColumns = ["snapId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["snapId"])],
)
data class TextOverlayEntity(
    @PrimaryKey
    val id: String,
    val snapId: String,
    val orderIndex: Int,
    val text: String,
    val normalizedX: Float,
    val normalizedY: Float,
    val colorArgb: Int,
    val fontSizeSp: Float,
    val bgStyle: String,
    val fontOption: String,
)

@Entity(
    tableName = "strokes",
    foreignKeys = [
        ForeignKey(
            entity = SnapEntity::class,
            parentColumns = ["id"],
            childColumns = ["snapId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["snapId"])],
)
data class StrokeEntity(
    @PrimaryKey
    val id: String,
    val snapId: String,
    val orderIndex: Int,
    val pointsBlob: ByteArray,
    val colorArgb: Int,
    val strokeWidthDp: Float,
    val brushType: String,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StrokeEntity) return false
        return id == other.id &&
            snapId == other.snapId &&
            orderIndex == other.orderIndex &&
            pointsBlob.contentEquals(other.pointsBlob) &&
            colorArgb == other.colorArgb &&
            strokeWidthDp == other.strokeWidthDp &&
            brushType == other.brushType
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + snapId.hashCode()
        result = 31 * result + orderIndex
        result = 31 * result + pointsBlob.contentHashCode()
        result = 31 * result + colorArgb
        result = 31 * result + strokeWidthDp.hashCode()
        result = 31 * result + brushType.hashCode()
        return result
    }
}

@Entity(
    tableName = "drafts",
    indices = [Index(value = ["updatedAtMillis"])],
)
data class DraftEntity(
    @PrimaryKey
    val id: String,
    val snapId: String?,
    val baseFile: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val width: Int,
    val height: Int,
)

@Entity(
    tableName = "draft_text_overlays",
    foreignKeys = [
        ForeignKey(
            entity = DraftEntity::class,
            parentColumns = ["id"],
            childColumns = ["draftId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["draftId"])],
)
data class DraftTextOverlayEntity(
    @PrimaryKey
    val id: String,
    val draftId: String,
    val orderIndex: Int,
    val text: String,
    val normalizedX: Float,
    val normalizedY: Float,
    val colorArgb: Int,
    val fontSizeSp: Float,
    val bgStyle: String,
    val fontOption: String,
)

@Entity(
    tableName = "draft_strokes",
    foreignKeys = [
        ForeignKey(
            entity = DraftEntity::class,
            parentColumns = ["id"],
            childColumns = ["draftId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["draftId"])],
)
data class DraftStrokeEntity(
    @PrimaryKey
    val id: String,
    val draftId: String,
    val orderIndex: Int,
    val pointsBlob: ByteArray,
    val colorArgb: Int,
    val strokeWidthDp: Float,
    val brushType: String,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DraftStrokeEntity) return false
        return id == other.id &&
            draftId == other.draftId &&
            orderIndex == other.orderIndex &&
            pointsBlob.contentEquals(other.pointsBlob) &&
            colorArgb == other.colorArgb &&
            strokeWidthDp == other.strokeWidthDp &&
            brushType == other.brushType
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + draftId.hashCode()
        result = 31 * result + orderIndex
        result = 31 * result + pointsBlob.contentHashCode()
        result = 31 * result + colorArgb
        result = 31 * result + strokeWidthDp.hashCode()
        result = 31 * result + brushType.hashCode()
        return result
    }
}

data class SnapWithAnnotations(
    @Embedded
    val snap: SnapEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "snapId",
    )
    val textOverlays: List<TextOverlayEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "snapId",
    )
    val strokes: List<StrokeEntity>,
)

data class DraftWithAnnotations(
    @Embedded
    val draft: DraftEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "draftId",
    )
    val textOverlays: List<DraftTextOverlayEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "draftId",
    )
    val strokes: List<DraftStrokeEntity>,
)
