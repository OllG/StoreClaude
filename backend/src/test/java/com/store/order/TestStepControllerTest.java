package com.store.order;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.store.common.NotFoundException;
import org.junit.jupiter.api.Test;

class TestStepControllerTest {

    @Test
    void theStepsDoNotExistUnlessTurnedOn() {
        TestStepController off = new TestStepController(null, false);
        assertThatThrownBy(() -> off.advanceOwn(null, 1)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> off.advanceAsGuest(null)).isInstanceOf(NotFoundException.class);
    }
}
