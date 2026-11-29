package vn.bmy.leasing.exception;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import vn.bmy.common.error.DomainException;

/** Dịch vi phạm ràng buộc {@code occupancy_no_overlap} (lịch phòng chồng ngày) thành lỗi nghiệp vụ. */
public final class OccupancyOverlap {

    static final String CONSTRAINT = "occupancy_no_overlap";

    private OccupancyOverlap() {
    }

    /**
     * Lỗi để ném thay cho {@code e}: vi phạm {@code occupancy_no_overlap} thành 409 {@code OCCUPANCY_OVERLAP} (không
     * nêu hợp đồng kia); lỗi khác trả lại nguyên {@code e}.
     */
    public static RuntimeException translate(DataIntegrityViolationException e) {
        if (Constraints.is(e, CONSTRAINT)) {
            return new DomainException(HttpStatus.CONFLICT, "OCCUPANCY_OVERLAP",
                    "Phòng đã có hợp đồng khác trong khoảng ngày này");
        }
        return e;
    }
}
