.DEFAULT_GOAL := verify
.PHONY: sync pack-sync verify quality lint format typecheck security deadcode yaml workflows check test build refresh bootstrap companion companion-check source-archive ci-java smoke-ship release-check release-reconcile release-modrinth release-curseforge curseforge-check modrinth-profile-check

UV ?= uv
PACK_TOOLS := tools/pack
MOD_PROJECT := mods/aeroscapes-reimagine
GRADLE ?= ./gradlew --no-daemon
UV_RUN := $(UV) run --locked --project $(PACK_TOOLS)
export UV_CACHE_DIR := $(CURDIR)/.cache/uv
export UV_PYTHON_INSTALL_DIR := $(CURDIR)/.cache/uv/python
export UV_PYTHON_BIN_DIR := $(CURDIR)/.cache/uv/bin
export GRADLE_USER_HOME := $(CURDIR)/.cache/gradle
export GOCACHE := $(CURDIR)/.cache/go-build
export GOMODCACHE := $(CURDIR)/.cache/go-mod
export JAVA_HOME

ci-java:
	tools/ci/install-java.sh

pack-sync:
	$(UV) sync --locked --project $(PACK_TOOLS)

sync: pack-sync

verify: quality check test modrinth-profile-check

quality: lint typecheck security deadcode yaml workflows companion-check

lint:
	cd $(PACK_TOOLS) && $(UV) run --locked ruff check src tests
	cd $(PACK_TOOLS) && $(UV) run --locked ruff format --check src tests

format:
	cd $(PACK_TOOLS) && $(UV) run --locked ruff format src tests
	cd $(MOD_PROJECT) && $(GRADLE) spotlessApply

smoke-ship: companion-check
	tools/pack/scripts/ship-smoke.sh "$(JAVA_BINARY)" "$(EULA_FILE)"

.PHONY: model-preview
SUBJECT ?= hexcasting:staff/oak
PREVIEW_OUT ?= $(CURDIR)/.runtime/model-preview
PREVIEW_SIZE ?= 400x250
PREVIEW_FOV ?= 70
PREVIEW_TICK ?= 0
PREVIEW_TINT ?= d49bfa
PREVIEW_KIND ?= INGREDIENT
PREVIEW_REFINED ?= true
PREVIEW_ARM ?= classic
PREVIEW_ASSETS ?= $(CURDIR)/$(MOD_PROJECT)/build/equipment-check/pack/resourcepacks/aeroscapes-reimagine-refined-compat/assets
model-preview:
	cd $(MOD_PROJECT) && ./gradlew --console plain modelPreview "-PpreviewSubject=$(SUBJECT)" "-PpreviewOutput=$(abspath $(PREVIEW_OUT))" "-PpreviewSize=$(PREVIEW_SIZE)" "-PpreviewFov=$(PREVIEW_FOV)" "-PpreviewTick=$(PREVIEW_TICK)" "-PpreviewTint=$(PREVIEW_TINT)" "-PpreviewKind=$(PREVIEW_KIND)" "-PpreviewRefined=$(PREVIEW_REFINED)" "-PpreviewArm=$(PREVIEW_ARM)" "-PpreviewAssets=$(abspath $(PREVIEW_ASSETS))"

companion:
	cd $(MOD_PROJECT) && $(GRADLE) check jar simulatedAdditionsLocatorJar
	cp $(MOD_PROJECT)/build/libs/aeroscapes-reimagine-0.1.0.jar pack/mods/aeroscapes-reimagine-0.1.0.jar
	cp $(MOD_PROJECT)/build/libs/aeroscapes-simulated-additions-locator-0.1.0.jar pack/mods/aeroscapes-simulated-additions-locator-0.1.0.jar
	$(UV_RUN) aeroscapes-pack source-archive

source-archive:
	$(UV_RUN) aeroscapes-pack source-archive

companion-check:
	cd $(MOD_PROJECT) && $(GRADLE) check jar simulatedAdditionsLocatorJar
	cmp $(MOD_PROJECT)/build/libs/aeroscapes-reimagine-0.1.0.jar pack/mods/aeroscapes-reimagine-0.1.0.jar
	cmp $(MOD_PROJECT)/build/libs/aeroscapes-simulated-additions-locator-0.1.0.jar pack/mods/aeroscapes-simulated-additions-locator-0.1.0.jar

typecheck:
	cd $(PACK_TOOLS) && $(UV) run --locked ty check

security:
	cd $(PACK_TOOLS) && $(UV) run --locked bandit -c pyproject.toml -r src

deadcode:
	cd $(PACK_TOOLS) && $(UV) run --locked vulture

yaml:
	$(UV_RUN) yamllint --strict .github/workflows

workflows:
	cd tools/actions && go run -mod=readonly github.com/rhysd/actionlint/cmd/actionlint

check:
	$(UV_RUN) aeroscapes-pack check

test:
	cd $(PACK_TOOLS) && $(UV) run --locked pytest

bootstrap:
	$(UV_RUN) aeroscapes-pack bootstrap

refresh:
	$(UV_RUN) aeroscapes-pack refresh

build:
	$(UV_RUN) aeroscapes-pack build

release-reconcile:
	$(UV_RUN) python -m aeroscapes_pack.release_queue

release-check:
	$(UV_RUN) python -m aeroscapes_pack.release_check

release-modrinth:
	$(UV_RUN) python -m aeroscapes_pack.modrinth_release

modrinth-profile-check:
	$(UV_RUN) python -m aeroscapes_pack.modrinth_profile

curseforge-check:
	$(UV_RUN) python -m aeroscapes_pack.curseforge_pack

release-curseforge:
	$(UV_RUN) python -m aeroscapes_pack.curseforge_release

.PHONY: build-release-client-zip
build-release-client-zip:
	$(UV_RUN) aeroscapes-pack build-release-client-zip
