# FastAPI Health Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** Deliver a minimal FastAPI backend that exposes /health returning an explicit JSON contract so the API surface is testable.

**Architecture:** Build a tiny FastAPI service anchored by pp/main.py that wires a router defined under pp/api/rooms.py; the health endpoint lives in that router. Tests run against the ASGI app via HTTPX-backed clients so failure surfaces before any implementation.

**Tech Stack:** FastAPI, Uvicorn, Pydantic, Pytest, HTTPX.

---

### Task 1: Health check API

**Files:**
- Create: server/tests/test_health.py
- Modify: server/pyproject.toml
- Modify: server/app/__init__.py
- Modify: server/app/main.py
- Modify: server/app/api/__init__.py
- Modify: server/app/api/rooms.py

- [ ] **Step 1: Write the failing test**

`python
import pytest
from httpx import AsyncClient

from app.main import app


@pytest.mark.anyio
async def test_health_endpoint_returns_expected_contract():
    async with AsyncClient(app=app, base_url= http://testserver) as client:
        response = await client.get(/health)

    assert response.status_code == 200
    assert response.json() == {
        code: 200,
        message: success,
        data: {status: ok},
    }
`

- [ ] **Step 2: Run the test to watch RED (Failing test)**

Run: cd server && python -m pytest tests/test_health.py -v
Expected failure: import or endpoint missing (e.g., ModuleNotFoundError: No module named 'app' or AttributeError on pp.main).

- [ ] **Step 3: Write the minimal implementation**

server/pyproject.toml
`	oml
[project]
name = game-server
version = 0.1.0
dependencies = [
    fastapi>=0.115.1,
    uvicorn[standard]>=0.23.0,
    pydantic>=2.7.0,
]

[project.optional-dependencies]
test = [
    pytest>=8.0,
    httpx>=0.27,
]

[build-system]
requires = [setuptools>=68.0, wheel]
build-backend = setuptools.build_meta
`

server/app/__init__.py
`python
from .main import app

__all__ = [app]
`

server/app/main.py
`python
from fastapi import FastAPI

from app.api import rooms


app = FastAPI()

app.include_router(rooms.router)
`

server/app/api/__init__.py
`python
from .rooms import router as rooms_router
`

server/app/api/rooms.py
`python
from fastapi import APIRouter

router = APIRouter()


@router.get(/health)
async def health() -> dict:
    return {code: 200, message: success, data: {status: ok}}
`

- [ ] **Step 4: Re-run the test to verify GREEN**

Run: cd server && python -m pytest tests/test_health.py -v
Expected result: test passes with clean output.

- [ ] **Step 5: Commit the change**

Run:
`ash
git add server/pyproject.toml server/app/__init__.py server/app/main.py \\
  server/app/api/__init__.py server/app/api/rooms.py server/tests/test_health.py
git commit -m feat: scaffold fastapi service
`

Plan complete and saved to docs/superpowers/plans/2026-04-12-fastapi-health.md. Two execution options:

1. Subagent-Driven (preferred) using superpowers:subagent-driven-development.
2. Inline Execution using superpowers:executing-plans (chosen, we will keep working in this session).
