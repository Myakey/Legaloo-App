package org.ambatujudge.legaloo.navigation

object Routes {
    const val WELCOME = "welcome"
    const val REGISTER = "register"
    const val LOGIN = "login"
    const val HOME = "home"
    const val COURSES = "courses"
    const val CHAT = "chat"
    const val PROFILE = "profile"
    const val LEADERBOARD = "leaderboard"
    /** Older accounts without a jenjang pick one here before anything else. */
    const val EDUCATION_LEVEL = "education_level"
    const val COURSE_ID_ARG = "courseId"
    const val LEVEL_ID_ARG = "levelId"
    const val COURSE_CONTENT = "course_content/{courseId}"
    const val LESSON = "lesson/{courseId}/{levelId}"
    const val EXAM_RESULT = "exam_result/{courseId}/{levelId}"
    const val JUDGE = "judge/{courseId}"
    val AUTH_ROUTES = setOf(WELCOME, REGISTER, LOGIN)
    /** Routes shown without the bottom bar. */
    val FULL_SCREEN_ROUTES = AUTH_ROUTES + EDUCATION_LEVEL

    /** Where a logged-in user lands: the jenjang screen until the account has one, then Home. */
    fun appStart(needsEducationLevel: Boolean) = if (needsEducationLevel) EDUCATION_LEVEL else HOME
    fun courseContent(courseId: Int) = "course_content/$courseId"
    fun lesson(courseId: Int, levelId: Int) = "lesson/$courseId/$levelId"
    fun examResult(courseId: Int, levelId: Int) = "exam_result/$courseId/$levelId"
    fun judge(courseId: Int) = "judge/$courseId"

    const val REMINDER = "reminder"
}
