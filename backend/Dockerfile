# Build stage: pure-Go build, no CGO (modernc.org/sqlite is a pure-Go driver).
FROM golang:1.23-alpine AS builder

WORKDIR /src

# go.sum is intentionally not committed; `go mod tidy` in the builder
# resolves and pins dependencies reproducibly enough for this service.
COPY go.mod ./
COPY *.go ./
RUN go mod tidy && \
    CGO_ENABLED=0 GOOS=linux go build -trimpath -ldflags="-s -w" -o /out/ideavault .

# Runtime stage: minimal alpine, non-root user.
FROM alpine:3.20

RUN adduser -D -u 10001 ideavault && \
    mkdir -p /data && \
    chown 10001:10001 /data

COPY --from=builder /out/ideavault /usr/local/bin/ideavault

ENV IDEAVAULT_DB=/data/ideavault.db

USER ideavault
VOLUME /data

EXPOSE 8090
ENTRYPOINT ["ideavault"]
