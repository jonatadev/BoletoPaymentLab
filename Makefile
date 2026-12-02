.DEFAULT_GOAL := help
.PHONY: help fmt-check test test-one integration docs-check security-check verify-fast verify defectdojo-up defectdojo-down defectdojo-import

export TEST
export VERBOSE
export REPORT

RUN = powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File scripts/make-check.ps1

help:
	@$(RUN) -Task help

fmt-check:
	@$(RUN) -Task fmt-check

test:
	@$(RUN) -Task test

test-one:
	@$(RUN) -Task test-one

integration:
	@$(RUN) -Task integration

docs-check:
	@$(RUN) -Task docs-check

security-check:
	@$(RUN) -Task security-check

verify-fast:
	@$(RUN) -Task verify-fast

verify:
	@$(RUN) -Task verify

defectdojo-up:
	docker compose -f compose.defectdojo.yaml up -d

defectdojo-down:
	docker compose -f compose.defectdojo.yaml down

defectdojo-import:
	@powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File scripts/defectdojo-import.ps1
