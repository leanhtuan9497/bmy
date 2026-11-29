package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.PeriodStatus;
import vn.bmy.leasing.entity.PropertySettings;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.PropertySettingsRepository;

/**
 * Xem trước hóa đơn đầu của hợp đồng nháp (Q-13), để người vận hành xem các dòng trước khi kích hoạt. Chỉ đọc: không
 * ghi, không phát sự kiện.
 */
@Service
public class FirstInvoicePreviewService {

    private final ContractService contracts;
    private final PropertySettingsRepository settings;
    private final BillingPeriodRepository periods;
    private final Clock clock;

    public FirstInvoicePreviewService(ContractService contracts, PropertySettingsRepository settings,
            BillingPeriodRepository periods, Clock clock) {
        this.contracts = contracts;
        this.settings = settings;
        this.periods = periods;
        this.clock = clock;
    }

    /**
     * Hóa đơn đầu nếu kích hoạt vào {@code activationDate} ({@code null}: hôm nay giờ Việt Nam). Không phải nháp: 409
     * {@code CONTRACT_NOT_DRAFT}. Ngày đọc lấy từ cài đặt cơ sở (chưa có dòng thì 25); kỳ đã chốt đọc từ
     * {@code billing_period} của cơ sở.
     */
    @Transactional(readOnly = true)
    public FirstInvoice preview(UUID contractId, LocalDate activationDate) {
        Contract contract = contracts.get(contractId);
        if (contract.getStatus() != ContractStatus.DRAFT) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_NOT_DRAFT",
                    "Chỉ xem trước hóa đơn đầu của hợp đồng nháp");
        }
        return calculate(contract, activationDate == null ? LocalDate.now(clock) : activationDate);
    }

    /**
     * Gom đầu vào của {@link FirstInvoiceCalculator} từ hợp đồng và database rồi tính: dùng chung cho xem trước và cho
     * kích hoạt ({@link ActivationService}), để hai bên không lệch nhau. Chạy trong giao dịch của người gọi; không
     * kiểm trạng thái hợp đồng.
     */
    public FirstInvoice calculate(Contract contract, LocalDate activationDate) {
        UUID propertyId = contract.getPropertyId();
        int readingDay = settings.findById(propertyId).map(PropertySettings::getReadingDay)
                .orElse(PropertySettings.DEFAULT_READING_DAY);
        Set<YearMonth> closed = periods.findPeriodMonths(propertyId, PeriodStatus.CLOSED).stream()
                .map(YearMonth::parse).collect(Collectors.toUnmodifiableSet());
        return FirstInvoiceCalculator.calculate(contract.getSchedule(), readingDay, contract.getStartDate(),
                contract.getEndDate(), contract.getDepositVnd(), d -> contracts.rentAt(contract, d), activationDate,
                closed::contains);
    }
}
