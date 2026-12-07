package com.mirawuse.sportspot.presentation.testsupport

import com.mirawuse.sportspot.domain.model.review.Review
import com.mirawuse.sportspot.domain.model.spot.SpotId
import com.mirawuse.sportspot.domain.repository.ReviewRepository

internal class FakeReviewRepository : ReviewRepository {
    val items = mutableListOf<Review>()
    var readSpot: suspend (SpotId) -> List<Review> = { spot -> items.filter { it.spotId == spot } }
    var readOwner: suspend (String) -> List<Review> = { owner -> items.filter { it.authorId == owner } }
    var writeFailure: Exception? = null
    var writeCount = 0
        private set

    override suspend fun getReviewsBySpot(spotId: SpotId): List<Review> = readSpot(spotId)

    override suspend fun getReviewsByUser(userId: String): List<Review> = readOwner(userId)

    override suspend fun createReview(
        userId: String,
        spotId: SpotId,
        rating: Int,
        text: String,
        title: String?,
    ): Review {
        writeCount++
        writeFailure?.let { throw it }
        return Review("review-$writeCount", spotId, userId, rating, text, title = title).also(items::add)
    }

    override suspend fun updateReview(
        userId: String,
        reviewId: String,
        rating: Int,
        text: String,
        title: String?,
    ): Review {
        writeCount++
        writeFailure?.let { throw it }
        val index = items.indexOfFirst { it.id == reviewId && it.authorId == userId }
        return items[index].copy(rating = rating, text = text, title = title).also { items[index] = it }
    }

    override suspend fun deleteReview(
        userId: String,
        reviewId: String,
    ) {
        writeCount++
        writeFailure?.let { throw it }
        check(items.removeAll { it.id == reviewId && it.authorId == userId })
    }
}
