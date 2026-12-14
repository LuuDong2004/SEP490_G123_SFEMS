import { createContext, useContext } from "react";

/**
 * Báo cho khối nội dung (tệp đính kèm, thiết bị) biết nó đang chiếm kín khung bên phải của hộp hồ sơ.
 * Khi đó khối giãn kín chiều cao, lúc trống thì chữ nằm giữa khung. Ngoài trường hợp này khối giữ dáng gọn.
 */
export const FillPanelContext = createContext(false);

export const useFillPanel = () => useContext(FillPanelContext);
