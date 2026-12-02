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

# Requires compose.defectdojo.yaml in COMPOSE_FILE. PostgreSQL is shared, so
# defectdojo-down stops only the DefectDojo containers.
DEFECTDOJO_APP = defectdojo-nginx defectdojo-uwsgi defectdojo-celeryworker defectdojo-celerybeat

defectdojo-up:
	docker compose --profile defectdojo up -d $(DEFECTDOJO_APP)

defectdojo-down:
	docker compose --profile defectdojo stop $(DEFECTDOJO_APP) defectdojo-valkey

defectdojo-import:
	@powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File scripts/defectdojo-import.ps1
