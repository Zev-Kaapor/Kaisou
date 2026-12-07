package com.kaisou.app.features.user.data

// Project resources
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.title.data.TitleReview

// A review a person wrote and the title it is about
data class UserReview(val review: TitleReview, val card: CardUi)

// A page of the reviews of a person, and whether there are more
class UserReviewsPage(val reviews: List<UserReview>, val hasMore: Boolean)
