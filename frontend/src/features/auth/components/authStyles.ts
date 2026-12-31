import { BTN_DANGER, BTN_PRIMARY, BTN_SECONDARY } from '@/shared/styles/buttonStyles'

/** 로그인 화면의 버튼은 입력칸과 같은 높이(44px)에 너비를 꽉 채운다 */
const FULL = 'h-11 w-full !py-0 !text-[14px]'

export const AUTH_BTN_PRIMARY = `${BTN_PRIMARY} ${FULL}`
export const AUTH_BTN_SECONDARY = `${BTN_SECONDARY} ${FULL}`
export const AUTH_LINK = 'text-[13px] font-semibold text-brand hover:underline dark:text-brand-dark'

/** 계정 페이지의 버튼은 모두 같은 크기다 */
const SMALL = 'h-9 w-[92px] shrink-0 !px-0 !py-0 tabular-nums'

export const ACCOUNT_BTN_PRIMARY = `${BTN_PRIMARY} ${SMALL}`
export const ACCOUNT_BTN_SECONDARY = `${BTN_SECONDARY} ${SMALL}`
export const ACCOUNT_BTN_DANGER = `${BTN_DANGER} ${SMALL}`
