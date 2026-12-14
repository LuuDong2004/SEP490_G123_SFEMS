/**
 * Bỏ qua lỗi đã báo cho người dùng. `onFinish` của Refine ném lại lỗi lưu sau khi đã hiện thông báo,
 * không bắt thì trình duyệt ghi "unhandled rejection".
 */
export function swallow(): void {}
