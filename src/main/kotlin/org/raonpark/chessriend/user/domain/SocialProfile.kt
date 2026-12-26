package org.raonpark.chessriend.user.domain

/** 외부 로그인 수단 (DB 저장용. API 응답에는 내보내지 않는다) */
enum class AuthProvider {
    GOOGLE,
}

/**
 * 외부 로그인이 알려 준 사용자 정보.
 *
 * @property providerUserId 그 서비스 안에서 바뀌지 않는 ID (구글은 `sub`)
 * @property emailVerified 그 서비스가 이메일 주인임을 확인한 적이 있는지
 * @property emailOwnerGuaranteed 지금도 그 이메일의 주인임을 서비스가 보장하는지. [emailVerified] 만으로는 확인한 뒤에
 * 주소가 다른 사람에게 넘어갔을 수 있어(회사·학교 메일 등), 이 값이 false 면 이미 있는 사용자에 잇지 않는다
 */
data class SocialProfile(
    val provider: AuthProvider,
    val providerUserId: String,
    val email: String,
    val emailVerified: Boolean,
    val emailOwnerGuaranteed: Boolean,
    val name: String?,
) {
    init {
        require(providerUserId.isNotBlank()) { "providerUserId must not be blank" }
        require(email.isNotBlank() && email.length <= User.MAX_EMAIL_LENGTH) {
            "email must be 1..${User.MAX_EMAIL_LENGTH} characters"
        }
    }

    /** 저장·비교에 쓰는 이메일 */
    val normalizedEmail: String get() = email.trim().lowercase()

    /** 처음 가입할 때 쓸 닉네임 — 이름이 없으면 이메일 앞부분 */
    val initialNickname: String
        get() = name?.trim()?.takeIf { it.isNotEmpty() }?.take(User.MAX_NICKNAME_LENGTH)
            ?: User.defaultNickname(normalizedEmail)
}
