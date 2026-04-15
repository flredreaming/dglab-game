# Room Entry Connection Mode Design

## Goal

Add explicit connection-mode dialogs to the room entry flow so users can choose between local room actions and network-based room actions without changing the existing game flow.

## Scope

This change covers only the room-entry experience:

- Tapping `创建房间` opens a dialog with:
  - `本机房间`: create with the local repository
  - `远程联机`: not implemented yet, show a toast/message
- Tapping `加入房间` opens a dialog with:
  - `本机房间`: join by room id using the local repository
  - `远程房间`: not implemented yet, show a toast/message
  - `局域网 IP 找房间`: join by manual `IP:port` plus room id using the remote repository

Out of scope for this iteration:

- Automatic LAN room discovery
- Public remote matchmaking
- Persisting server address between launches

## UX

The room entry screen keeps the existing player-name input. The create and join buttons no longer perform the action directly. Instead they open a mode-selection dialog.

Create dialog:

- Local create is one tap after entering player name
- Remote create is a placeholder action and surfaces a short "not implemented" message

Join dialog:

- Local join uses the existing room id field
- LAN join requires both server address and room id
- Remote join is a placeholder action and surfaces a short "not implemented" message

The screen exposes the manual server address field as part of the join flow and keeps a reserved state hook for future LAN discovery results.

## Architecture

Repository selection becomes action-scoped instead of app-scoped:

- Local create/local join continue using `LocalGameRepository`
- LAN join builds a temporary remote repository from the manual address and uses it for create/join plus subsequent room observation
- Future remote/public networking can reuse the same repository-selection boundary

`AppNavHost` remains the orchestration layer because it already owns navigation and long-lived view models. The room entry view model owns only screen state and dialog visibility, not repositories.

## State Model

`RoomEntryUiState` will gain:

- dialog visibility for create/join mode pickers
- manual server address input
- a reserved list/flag for future LAN discovery

Transient one-shot messages stay outside the state model and will be surfaced through existing event patterns at the navigation layer.

## Testing

Add focused tests for:

- dialog visibility state transitions in `RoomEntryViewModel`
- room-entry UI showing dialogs and fields
- `AppNavHost` choosing the correct action path for local create/local join/LAN join
- placeholder remote options surfacing a message without changing navigation

## Future Hook

The LAN path will use a repository factory that takes a manual address now. Later, automatic discovery can populate the same address field or directly feed the same factory without changing the screen contract.
