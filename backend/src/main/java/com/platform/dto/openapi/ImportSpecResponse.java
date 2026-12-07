package com.platform.dto.openapi;

import com.platform.dto.explorer.ApiOperationDto;
import com.platform.dto.explorer.ApiSpecDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImportSpecResponse {
    private ApiSpecDto spec;
    private List<ApiOperationDto> operations;
}
