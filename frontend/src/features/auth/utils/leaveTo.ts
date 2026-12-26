/** 라우터를 거치지 않고 페이지를 새로 연다 (jsdom이 페이지 이동을 못 해 테스트에서 바꿔 끼운다) */
export function leaveTo(path: string): void {
  window.location.assign(path)
}
