package com.platform.dto.project;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectMemberRequest {
    @Email(message = "Valid email is required")
    private String email;

    @NotBlank(message = "Role is required (ADMIN, MEMBER, or VIEWER)")
    @Builder.Default
    private String role = "MEMBER";
}
