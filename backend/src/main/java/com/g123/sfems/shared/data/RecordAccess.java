package com.g123.sfems.shared.data;

/**
 * Kiểm người gọi có đọc / sửa được một bản ghi không. Tệp đính kèm và nhật ký duyệt gắn vào bản ghi của nhiều feature
 * bằng cặp {@code (resource, id)}, nên mỗi feature khai một bean để tự trả lời.
 * Resource không có bean thì không đính kèm tệp được.
 */
public interface RecordAccess {

    /** Tên resource, trùng với mã quyền và đường dẫn API. */
    String resource();

    /** Resource dùng để xét mã quyền, thường là chính nó. Dòng của một phiếu thì trả resource của phiếu. */
    default String permission() {
        return resource();
    }

    /** Đuôi tệp được nhận, {@code null} là theo danh sách chung. Ví dụ cán bộ chỉ nhận ảnh đại diện. */
    default java.util.Set<String> allowedExtensions() {
        return null;
    }

    /** Dung lượng tối đa một tệp (byte), 0 là theo mức chung. */
    default long maxBytes() {
        return 0;
    }

    /** Ném {@code ResourceNotFoundException} nếu bản ghi ngoài phạm vi đọc. */
    void checkReadable(Long id);

    /** Ném {@code ResourceNotFoundException} nếu bản ghi ngoài phạm vi ghi. */
    void checkWritable(Long id);

    /**
     * Kiểm được thêm / xoá tệp đính kèm không, mặc định như ghi. Phiếu đã trình duyệt thì không được, vì người duyệt đang
     * xét tệp đó.
     */
    default void checkAttachmentsEditable(Long id) {
        checkWritable(id);
    }
}
