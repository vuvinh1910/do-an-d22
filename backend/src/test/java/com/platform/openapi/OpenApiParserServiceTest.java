package com.platform.openapi;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OpenApiParserServiceTest {
    private final OpenApiParserService parser = new OpenApiParserService();

    @Test
    void parsesTheSampleYaml() {
        var spec = parser.parse("""
                openapi: 3.0.3
                info: {title: Simple User API, version: 1.0.0}
                paths:
                  /users:
                    get:
                      operationId: getUsers
                      responses:
                        '200': {description: OK}
                """, SpecFormat.YAML);

        assertThat(spec.title()).isEqualTo("Simple User API");
        assertThat(spec.endpoints()).singleElement().satisfies(endpoint -> {
            assertThat(endpoint.method()).isEqualTo("GET");
            assertThat(endpoint.path()).isEqualTo("/users");
            assertThat(endpoint.operationId()).isEqualTo("getUsers");
            assertThat(endpoint.responsesSchema().has("200")).isTrue();
        });
    }

    @Test
    void extractsParametersSchemasResponsesAndSecurity() {
        var spec = parser.parse("""
                openapi: 3.0.3
                info: {title: Users, version: 1.0.0}
                security:
                  - bearerAuth: []
                paths:
                  /users/{id}:
                    parameters:
                      - $ref: '#/components/parameters/Id'
                      - {name: mode, in: query, schema: {type: string, enum: [basic]}}
                    post:
                      operationId: updateUser
                      summary: Update a user
                      parameters:
                        - {name: mode, in: query, schema: {type: string, enum: [advanced]}}
                        - {name: X-Client, in: header, required: true, schema: {type: string}}
                      requestBody:
                        content:
                          application/json:
                            schema: {$ref: '#/components/schemas/User'}
                      responses:
                        '200': {$ref: '#/components/responses/User'}
                        '400':
                          description: Invalid user
                          content:
                            application/json:
                              schema: {type: object}
                    get:
                      security: []
                      responses:
                        '200': {description: OK}
                components:
                  parameters:
                    Id: {name: id, in: path, required: true, schema: {type: integer, minimum: 1, maximum: 99}}
                  responses:
                    User:
                      description: Updated user
                      content:
                        application/json:
                          schema: {$ref: '#/components/schemas/User'}
                  schemas:
                    User:
                      type: object
                      properties:
                        email: {type: string, format: email}
                        manager: {$ref: '#/components/schemas/User'}
                  securitySchemes:
                    bearerAuth: {type: http, scheme: bearer}
                """, SpecFormat.YAML);

        var endpoint = spec.endpoints().stream().filter(item -> item.method().equals("POST")).findFirst().orElseThrow();
        assertThat(endpoint.summary()).isEqualTo("Update a user");
        assertThat(endpoint.parameters()).hasSize(3);
        assertThat(endpoint.parameters().at("/0/schema/minimum").asInt()).isEqualTo(1);
        assertThat(endpoint.parameters().at("/0/schema/maximum").asInt()).isEqualTo(99);
        assertThat(endpoint.parameters().at("/1/schema/enum/0").asText()).isEqualTo("advanced");
        assertThat(endpoint.parameters().at("/2/required").asBoolean()).isTrue();
        String reference = endpoint.requestSchema().path("$ref").asText().substring(1);
        var user = endpoint.requestSchema().at(reference);
        assertThat(user.at("/properties/email/format").asText()).isEqualTo("email");
        assertThat(user.at("/properties/manager/$ref").asText()).isEqualTo("#" + reference);
        assertThat(endpoint.responsesSchema().path("200")).isEqualTo(endpoint.requestSchema());
        assertThat(endpoint.responsesSchema().at("/400/type").asText()).isEqualTo("object");
        assertThat(endpoint.security().at("/0/bearerAuth/scheme").asText()).isEqualTo("bearer");
        assertThat(spec.endpoints().stream().filter(item -> item.method().equals("GET")).findFirst().orElseThrow()
                .security().isEmpty()).isTrue();
    }

    @Test
    void preservesOpenApi31SchemaKeywords() {
        var spec = parser.parse("""
                {"openapi":"3.1.0","info":{"title":"Users","version":"1"},"paths":{"/users":{"get":{
                  "responses":{"200":{"description":"OK","content":{"application/json":{
                    "schema":{"type":["string","null"],"anyOf":[false,{"const":"yes"}]}
                  }}}}
                }}}}
                """, SpecFormat.JSON);

        var schema = spec.endpoints().getFirst().responsesSchema().path("200");
        assertThat(schema.at("/type/1").asText()).isEqualTo("null");
        assertThat(schema.at("/anyOf/0").isBoolean()).isTrue();
        assertThat(schema.at("/anyOf/1/const").asText()).isEqualTo("yes");
    }

    @Test
    void rejectsInvalidAndUnsupportedDocuments() {
        assertThatThrownBy(() -> parser.parse("{", SpecFormat.JSON)).isInstanceOf(InvalidOpenApiException.class);
        assertThatThrownBy(() -> parser.parse("swagger: '2.0'", SpecFormat.YAML))
                .isInstanceOf(InvalidOpenApiException.class).hasMessageContaining("3.0 and 3.1");
        assertThatThrownBy(() -> parser.parse("openapi: 3.0.3\npaths: {}", SpecFormat.YAML))
                .isInstanceOf(InvalidOpenApiException.class);
    }

    @Test
    void rejectsExternalAndUnresolvedSchemaReferences() {
        String yaml = """
                openapi: 3.0.3
                info: {title: Users, version: 1.0.0}
                paths:
                  /users:
                    get:
                      responses:
                        '200':
                          description: OK
                          content:
                            application/json:
                              schema: {$ref: '%s'}
                """;
        assertThatThrownBy(() -> parser.parse(yaml.formatted("other.yaml#/User"), SpecFormat.YAML))
                .isInstanceOf(InvalidOpenApiException.class).hasMessageContaining("local JSON Pointers");
        assertThatThrownBy(() -> parser.parse(yaml.formatted("#/components/schemas/Missing"), SpecFormat.YAML))
                .isInstanceOf(InvalidOpenApiException.class).hasMessageContaining("Missing");
    }
}
